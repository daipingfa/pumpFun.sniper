package com.pump.trade.monitor;

import com.pump.common.constants.TradeConstants;
import com.pump.trade.Position;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 持仓监控服务
 * 负责更新持仓数据、计算盈亏、管理价格历史
 */
@Slf4j
@Service
public class PositionMonitorService {
    
    /**
     * 更新持仓数据
     * @param position 持仓对象
     * @param currentPrice 当前价格
     */
    public void updatePositionData(Position position, BigDecimal currentPrice) {
        if (position == null || currentPrice == null) {
            return;
        }
        
        // 检查价格是否有效变动（超过 0.1%）
        updatePriceChangeTracking(position, currentPrice);
        
        // 更新当前价格
        position.setCurrentPrice(currentPrice);
        
        // 计算市值
        position.setMarketValue(position.getAmount().multiply(currentPrice));
        
        // 计算盈亏
        position.setProfitLoss(position.getMarketValue().subtract(position.getTotalCost()));
        
        // 更新历史最高价（用于追踪止盈）
        if (position.getHighestPrice() == null || 
            currentPrice.compareTo(position.getHighestPrice()) > 0) {
            position.setHighestPrice(currentPrice);
        }
        
        // 记录价格点（用于趋势评分）
        // 目前 PriceService 没有返回 Volume，暂时传入 0
        position.getPriceHistory().add(
                new Position.PricePoint(currentPrice, System.currentTimeMillis(), 0L));
        
        // 限制历史数据长度，避免内存溢出（保留最近 120 个点，约 2 分钟）
        while (position.getPriceHistory().size() > 120) {
            position.getPriceHistory().remove(0);
        }
        
        // 计算盈亏百分比
        if (position.getTotalCost().compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal pnlPercent = position.getProfitLoss()
                    .divide(position.getTotalCost(), TradeConstants.PERCENT_SCALE, RoundingMode.HALF_UP)
                    .multiply(new BigDecimal("100"));
            position.setProfitLossPercent(pnlPercent);
        }
        
        // 设置未实现盈亏
        position.setUnrealizedPnl(position.getProfitLoss());
    }
    
    /**
     * 更新价格变动追踪
     * 只有当价格变化超过 0.1% 时，才视为有效变动，重置计时器
     */
    private void updatePriceChangeTracking(Position position, BigDecimal currentPrice) {
        BigDecimal lastPrice = position.getLastRecordedPrice();
        
        if (lastPrice == null) {
            position.setLastRecordedPrice(currentPrice);
            position.setLastPriceUpdateTime(System.currentTimeMillis());
            return;
        }
        
        BigDecimal diff = currentPrice.subtract(lastPrice).abs();
        BigDecimal threshold = lastPrice.multiply(TradeConstants.PRICE_CHANGE_THRESHOLD);
        
        // 如果变化 > 0.1%，则更新时间戳
        if (diff.compareTo(threshold) > 0) {
            position.setLastRecordedPrice(currentPrice);
            position.setLastPriceUpdateTime(System.currentTimeMillis());
        }
    }
    
    /**
     * 计算持仓回撤百分比
     * @param position 持仓
     * @return 回撤百分比，如果无法计算返回 null
     */
    public BigDecimal calculateDrawdown(Position position) {
        BigDecimal highest = position.getHighestPrice();
        BigDecimal current = position.getCurrentPrice();
        
        if (highest == null || current == null || 
            highest.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        
        return highest.subtract(current)
                .divide(highest, TradeConstants.PERCENT_SCALE, RoundingMode.HALF_UP)
                .multiply(new BigDecimal("100"));
    }
    
    /**
     * 计算持仓时长（秒）
     * @param position 持仓
     * @return 持仓时长秒数
     */
    public long calculateHoldingDuration(Position position) {
        if (position.getEntryTime() <= 0) {
            return 0;
        }
        return (System.currentTimeMillis() - position.getEntryTime()) / 1000;
    }
    
    /**
     * 判断价格是否有效
     */
    public boolean isValidPrice(BigDecimal price) {
        return price != null && price.compareTo(BigDecimal.ZERO) > 0;
    }
}

