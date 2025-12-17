package com.pump.trade.strategy;

import com.pump.trade.Position;
import com.pump.trade.config.TradeConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 自动交易策略
 * 封装止盈、止损、追踪止盈等策略逻辑
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AutoTradeStrategy {
    
    private final TradeConfig tradeConfig;
    
    /**
     * 止盈/止损动作类型
     */
    public enum Action {
        /** 保持持仓 */
        HOLD,
        /** 触发止盈 */
        TAKE_PROFIT,
        /** 触发止损 */
        STOP_LOSS,
        /** 追踪止盈卖出 */
        TRAILING_STOP,
        /** 趋势崩溃卖出 */
        TREND_COLLAPSE,
        /** 价格停滞卖出 */
        PRICE_STAGNATION
    }
    
    /**
     * 策略决策结果
     */
    public static class Decision {
        private final Action action;
        private final String reason;
        
        public Decision(Action action, String reason) {
            this.action = action;
            this.reason = reason;
        }
        
        public Action getAction() { return action; }
        public String getReason() { return reason; }
        public boolean shouldSell() { return action != Action.HOLD; }
    }
    
    /**
     * 检查是否触发止盈
     */
    public boolean checkTakeProfit(Position position) {
        TradeConfig.StrategyConfig strategy = tradeConfig.getStrategy();
        if (!strategy.isEnabled()) {
            return false;
        }
        
        BigDecimal profitPercent = position.getProfitLossPercent();
        return profitPercent != null && 
               profitPercent.doubleValue() >= strategy.getTakeProfitPercent();
    }
    
    /**
     * 检查是否触发止损
     */
    public boolean checkStopLoss(Position position) {
        TradeConfig.StrategyConfig strategy = tradeConfig.getStrategy();
        if (!strategy.isEnabled()) {
            return false;
        }
        
        BigDecimal profitPercent = position.getProfitLossPercent();
        return profitPercent != null && 
               profitPercent.doubleValue() <= strategy.getStopLossPercent();
    }
    
    /**
     * 检查追踪止盈
     * @param position 持仓
     * @param trailingPercent 回撤阈值百分比
     * @return 是否应该卖出
     */
    public boolean checkTrailingStop(Position position, double trailingPercent) {
        BigDecimal highest = position.getHighestPrice();
        if (highest == null || highest.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        
        BigDecimal current = position.getCurrentPrice();
        if (current == null || current.compareTo(BigDecimal.ZERO) <= 0) {
            return false;
        }
        
        // 回撤比例 = (Highest - Current) / Highest * 100
        BigDecimal pullback = highest.subtract(current)
                .divide(highest, 4, RoundingMode.HALF_UP)
                .multiply(new BigDecimal("100"));
        
        return pullback.doubleValue() >= trailingPercent;
    }
    
    /**
     * 检查价格停滞
     * @param position 持仓
     * @return 是否价格停滞
     */
    public boolean checkPriceStagnation(Position position) {
        TradeConfig.StrategyConfig strategy = tradeConfig.getStrategy();
        if (!strategy.isEnabled() || strategy.getPriceChangeTimeoutSeconds() <= 0) {
            return false;
        }
        
        long lastUpdate = position.getLastPriceUpdateTime();
        return System.currentTimeMillis() - lastUpdate > 
               strategy.getPriceChangeTimeoutSeconds() * 1000L;
    }
    
    /**
     * 综合评估策略决策（不使用趋势评分）
     */
    public Decision evaluate(Position position) {
        TradeConfig.StrategyConfig strategy = tradeConfig.getStrategy();
        if (!strategy.isEnabled()) {
            return new Decision(Action.HOLD, "策略未启用");
        }
        
        // 检查止盈
        if (checkTakeProfit(position)) {
            return new Decision(Action.TAKE_PROFIT, 
                    String.format("触发止盈: 收益 %.2f%% >= %.2f%%", 
                            position.getProfitLossPercent().doubleValue(),
                            strategy.getTakeProfitPercent()));
        }
        
        // 检查止损
        if (checkStopLoss(position)) {
            return new Decision(Action.STOP_LOSS,
                    String.format("触发止损: 收益 %.2f%% <= %.2f%%",
                            position.getProfitLossPercent().doubleValue(),
                            strategy.getStopLossPercent()));
        }
        
        // 检查价格停滞
        if (checkPriceStagnation(position)) {
            long stagnationSeconds = (System.currentTimeMillis() - position.getLastPriceUpdateTime()) / 1000;
            return new Decision(Action.PRICE_STAGNATION,
                    String.format("价格停滞 %d 秒 (阈值 %d 秒)",
                            stagnationSeconds,
                            strategy.getPriceChangeTimeoutSeconds()));
        }
        
        return new Decision(Action.HOLD, "继续持有");
    }
    
    /**
     * 基于趋势评分的策略决策
     * @param position 持仓
     * @param trendScore 趋势评分 (0-100)
     * @param isManipulationSuspected 是否疑似操纵
     */
    public Decision evaluateWithTrendScore(Position position, double trendScore, 
                                           boolean isManipulationSuspected) {
        TradeConfig.StrategyConfig strategy = tradeConfig.getStrategy();
        
        // 如果检测到操纵嫌疑，启用防御模式
        if (isManipulationSuspected) {
            log.warn("⚠️ 检测到操纵嫌疑: {}, 启用防御模式", position.getTokenMint());
            
            // 使用极窄的追踪止盈
            if (checkTrailingStop(position, 3.0)) {
                return new Decision(Action.TRAILING_STOP, "操纵防御: 回撤超过 3%");
            }
            
            // 如果收益已经很高，用更窄的追踪
            if (position.getProfitLossPercent() != null && 
                position.getProfitLossPercent().doubleValue() > 50) {
                if (checkTrailingStop(position, 2.0)) {
                    return new Decision(Action.TRAILING_STOP, "操纵防御(高收益): 回撤超过 2%");
                }
            }
        } else {
            // 正常趋势评分逻辑
            if (trendScore >= 70) {
                // 趋势强劲，保持持仓
                log.debug("🚀 趋势强劲 (Score: {}), 保持持仓: {}", 
                        String.format("%.1f", trendScore), position.getTokenMint());
            } else if (trendScore >= 50) {
                // 趋势中等，宽幅追踪止盈
                if (checkTrailingStop(position, 15.0)) {
                    return new Decision(Action.TRAILING_STOP, 
                            String.format("趋势中等(%.1f): 回撤超过 15%%", trendScore));
                }
            } else if (trendScore >= 30) {
                // 趋势偏弱，紧缩追踪止盈
                if (checkTrailingStop(position, 5.0)) {
                    return new Decision(Action.TRAILING_STOP,
                            String.format("趋势偏弱(%.1f): 回撤超过 5%%", trendScore));
                }
            } else {
                // 趋势崩溃，立即卖出
                return new Decision(Action.TREND_COLLAPSE,
                        String.format("趋势崩溃 (Score: %.1f < 30)", trendScore));
            }
        }
        
        // 仍然保留硬性止损
        if (checkStopLoss(position)) {
            return new Decision(Action.STOP_LOSS,
                    String.format("硬止损: 收益 %.2f%%",
                            position.getProfitLossPercent().doubleValue()));
        }
        
        return new Decision(Action.HOLD, "继续持有");
    }
    
    /**
     * 计算滚仓下单金额
     * @param currentBalance 当前余额
     * @param currentTotalAssets 当前总资产
     * @param initialTotalAssets 初始总资产
     * @return 建议下单金额（如果不触发滚仓则返回 null）
     */
    public BigDecimal calculateCompoundAmount(BigDecimal currentBalance,
                                              BigDecimal currentTotalAssets,
                                              BigDecimal initialTotalAssets) {
        TradeConfig.StrategyConfig strategy = tradeConfig.getStrategy();
        
        if (!strategy.isEnableCompoundMode() || 
            initialTotalAssets == null || 
            initialTotalAssets.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        
        // 计算收益率
        BigDecimal profitPercent = currentTotalAssets.subtract(initialTotalAssets)
                .divide(initialTotalAssets, 4, RoundingMode.HALF_UP)
                .multiply(new BigDecimal("100"));
        
        // 检查是否达到触发条件
        if (profitPercent.doubleValue() < strategy.getCompoundTriggerProfitPercent()) {
            return null;
        }
        
        // 计算滚仓金额
        BigDecimal percent = new BigDecimal(strategy.getCompoundTradePercent())
                .divide(new BigDecimal("100"), 4, RoundingMode.DOWN);
        BigDecimal compoundAmount = currentBalance.multiply(percent);
        
        log.info("🔥 触发滚仓模式! 当前收益率: {}% >= {}%, 下单金额: {} SOL",
                profitPercent, strategy.getCompoundTriggerProfitPercent(), compoundAmount);
        
        return compoundAmount;
    }
}

