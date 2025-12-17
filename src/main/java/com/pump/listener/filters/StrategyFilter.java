package com.pump.listener.filters;

import com.pump.listener.chain.AbstractTokenFilter;
import com.pump.listener.chain.FilterContext;
import com.pump.listener.model.TokenEvent;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 策略综合过滤器
 * 优先级：40（最后执行，综合前面所有结果）
 * 功能：基于前面所有过滤器的结果，进行综合策略判断
 */
@Component
public class StrategyFilter extends AbstractTokenFilter {
    
    @Override
    public String getName() {
        return "策略综合过滤器";
    }
    
    @Override
    public int getOrder() {
        return 40;
    }
    
    @Override
    protected boolean doFilter(TokenEvent event, FilterContext context) {
        // 获取前置过滤器的结果
        TokenAnalysisFilter.AnalysisResult analysisResult = context.getAttribute("analysisResult");
        OnChainFilter.OnChainResult onChainResult = context.getAttribute("onChainResult");
        OffChainFilter.OffChainResult offChainResult = context.getAttribute("offChainResult");
        
        if (onChainResult == null || offChainResult == null || analysisResult == null) {
            context.reject(getName(), "缺少前置过滤结果");
            return false;
        }
        
        StrategyResult result = new StrategyResult();
        
        try {
            // 执行各项策略检查
            checkCreatorHistory(onChainResult, result);
            checkLiquidity(onChainResult, result);
            checkTransferFee(onChainResult, result);
            checkTokenParams(onChainResult, result);
            checkSocialInfo(offChainResult, result);
            checkHolderDistribution(offChainResult, result);
            checkSellRestriction(onChainResult, result);
            
            // 将结果存储到 context
            context.setAttribute("strategyResult", result);
            context.addRiskScore(result.getRiskScore());
            result.getRejectReasons().forEach(context::addError);
            
            logger.info("策略过滤完成: 风险评分={}, 通过={}", result.getRiskScore(), result.isPassed());
            
            // 如果未通过，拒绝
            if (!result.isPassed()) {
                context.reject(getName(), String.join("; ", result.getRejectReasons()));
                return false;
            }
            
            return true;
            
        } catch (Exception e) {
            logger.error("策略过滤失败: {}", event.getMint(), e);
            context.addError("策略过滤失败: " + e.getMessage());
            context.addRiskScore(10);
            context.reject(getName(), "策略过滤异常: " + e.getMessage());
            return false;
        }
    }
    
    // ========== 策略检查方法 ==========
    
    private void checkCreatorHistory(OnChainFilter.OnChainResult on, StrategyResult r) {
        if (!on.isCreatorCheckPassed() || on.getCreatorRugCount() > 0) {
            r.reject("Creator 有 rug 历史");
            r.addRisk(50);
            r.creatorRugCheck = false;
        } else {
            r.creatorRugCheck = true;
        }
    }
    
    private void checkLiquidity(OnChainFilter.OnChainResult on, StrategyResult r) {
        if (on.getInitialLiquidity() < 1.0) {
            r.reject(String.format("初始流动性过低：%.2f SOL (<1 SOL)", on.getInitialLiquidity()));
            r.addRisk(30);
            r.liquidityCheck = false;
        } else {
            r.liquidityCheck = true;
        }
    }
    
    private void checkTransferFee(OnChainFilter.OnChainResult on, StrategyResult r) {
        if (on.getTransferFee() > 0) {
            r.reject(String.format("存在 Transfer Fee：%.2f%% (honeypot)", on.getTransferFee()));
            r.addRisk(40);
            r.transferFeeCheck = false;
        } else {
            r.transferFeeCheck = true;
        }
    }
    
    /**
     * 检查 Token 参数（业务验证和策略决策）
     * 基于 OnChainFilter 获取的数据进行业务规则验证
     */
    private void checkTokenParams(OnChainFilter.OnChainResult on, StrategyResult r) {
        logger.info("🔍 StrategyFilter.checkTokenParams 开始检查:");
        logger.info("   TotalSupply: {}", on.getTotalSupply());
        logger.info("   Decimals: {}", on.getDecimals());
        
        int d = on.getDecimals();
        long totalSupply = on.getTotalSupply();
        
        // 1. 检查 decimals
        if (d < 0) {
            // decimals 获取失败
            logger.warn("⚠️ Decimals 为 -1，说明 OnChainFilter 中未正确解析！");
            r.addRisk(10);
            r.tokenParamsCheck = false;
        } else if (d == 0 || d > 18) {
            // decimals 异常（超出合理范围）
            r.reject(String.format("Decimals 异常: %d (正常范围: 1-18, 常见: 6-9)", d));
            r.addRisk(20);
            r.tokenParamsCheck = false;
        } else if (d < 6 || d > 9) {
            // decimals 不在常见范围，但不拒绝，只加风险分
            logger.warn("Decimals 不在常见范围: {} (常见: 6-9)", d);
            r.addRisk(5);
            r.tokenParamsCheck = true;
        } else {
            // decimals 正常
            r.tokenParamsCheck = true;
            logger.info("   ✅ Decimals 检查通过: {}", d);
        }

        // 2. 检查 totalSupply
        // 如果检测到是 pump.fun 币，totalSupply 固定为 1e15，是正常的
        if (isPumpToken(totalSupply,d)) {
            r.tokenParamsCheck = true;
            return;
        }

       // 非 pump.fun 才检查供应异常
        if (totalSupply > 0) {
            // 例如超过 1e18 才算离谱（上限你可调整）
            if (totalSupply > 1_000_000_000_000_000_000L) {
                r.reject(String.format("Total Supply 异常巨大: %d", totalSupply));
                r.addRisk(25);
                r.tokenParamsCheck = false;
            } else {
                r.tokenParamsCheck = true;
            }
        }
    }


    boolean isPumpToken(long supply,Integer decimals) {
        // pump.fun 的标准 supply = 1e15
        if (supply == 1_000_000_000_000_000L) {
            return true;
        }
        // pump.fun decimals 通常是 6 或 9
        if (decimals == 6 || decimals == 9) {
            // 再结合 supply 判断
            if (supply > 900_000_000_000_000L && supply < 1_100_000_000_000_000L) {
                return true;
            }
        }
        return false;
    }

    private void checkSocialInfo(OffChainFilter.OffChainResult off, StrategyResult r) {
        if (!off.isSocialCheckPassed()) {
            r.reject("社交媒体校验失败");
            r.addRisk(15);
            r.socialCheck = false;
        } else {
            r.socialCheck = true;
        }
    }
    
    private void checkHolderDistribution(OffChainFilter.OffChainResult off, StrategyResult r) {
        if (!off.isHolderDistributionCheckPassed()) {
//            r.reject("持币过度集中");
//            r.addRisk(20);
            r.holderDistributionCheck = true;
        } else {
            r.holderDistributionCheck = true;
        }
    }
    
    private void checkSellRestriction(OnChainFilter.OnChainResult on, StrategyResult r) {
        if (on.isHasSellRestriction()) {
            r.reject("存在卖出限制 (honeypot)");
            r.addRisk(50);
        }
    }
    
    /**
     * 策略结果
     */
    public static class StrategyResult {
        private boolean passed = true;
        private int riskScore = 0;
        private final List<String> rejectReasons = new ArrayList<>();
        
        // 拆分的子检查标记
        private boolean creatorRugCheck;
        private boolean liquidityCheck;
        private boolean transferFeeCheck;
        private boolean tokenParamsCheck;
        private boolean socialCheck;
        private boolean holderDistributionCheck;
        
        public boolean isPassed() {
            return passed;
        }
        
        public int getRiskScore() {
            return riskScore;
        }
        
        public List<String> getRejectReasons() {
            return rejectReasons;
        }
        
        public boolean isCreatorRugCheck() {
            return creatorRugCheck;
        }
        
        public boolean isLiquidityCheck() {
            return liquidityCheck;
        }
        
        public boolean isTransferFeeCheck() {
            return transferFeeCheck;
        }
        
        public boolean isTokenParamsCheck() {
            return tokenParamsCheck;
        }
        
        public boolean isSocialCheck() {
            return socialCheck;
        }
        
        public boolean isHolderDistributionCheck() {
            return holderDistributionCheck;
        }
        
        public void addRisk(int score) {
            this.riskScore = Math.min(100, this.riskScore + score);
        }
        
        public void reject(String reason) {
            this.passed = false;
            this.rejectReasons.add(reason);
        }
    }
}

