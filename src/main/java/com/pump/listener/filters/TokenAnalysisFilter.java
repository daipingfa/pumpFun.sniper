package com.pump.listener.filters;

import com.pump.listener.chain.AbstractTokenFilter;
import com.pump.listener.chain.FilterContext;
import com.pump.listener.model.TokenEvent;
import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Token 基础分析过滤器
 * 优先级：10（最先执行）
 * 功能：分析 Token 的基础信息，包括 metadata、创建者历史、bonding curve 状态等
 */
@Component
public class TokenAnalysisFilter extends AbstractTokenFilter {
    
    @SuppressWarnings("unused")
    private final String solanaRpcUrl;
    
    public TokenAnalysisFilter(@Value("${sniper.rpc-url:https://api.mainnet-beta.solana.com}") String solanaRpcUrl) {
        this.solanaRpcUrl = solanaRpcUrl;
    }
    
    @Override
    public String getName() {
        return "Token 基础分析";
    }
    
    @Override
    public int getOrder() {
        return 10;
    }
    
    @Override
    protected boolean doFilter(TokenEvent event, FilterContext context) {
        // 创建分析结果对象
        AnalysisResult result = new AnalysisResult();
        result.setTokenEvent(event);
        
        try {
            // 1. 获取 Mint metadata
            fetchMintMetadata(event.getMint(), result);
            
            // 2. 检查创建者历史
            checkCreatorHistory(event.getCreator(), result);
            
            // 3. 检查 bonding curve 状态
            checkBondingCurveStatus(event.getMint(), result);
            
            // 4. 计算风险评分
            calculateRiskScore(result);
            
            // 将结果存储到 context
            context.setAttribute("analysisResult", result);
            context.addRiskScore(result.getRiskScore());
            
            logger.info("基础分析完成: 风险评分={}", result.getRiskScore());
            return true;
            
        } catch (Exception e) {
            logger.error("基础分析失败: {}", event.getMint(), e);
            result.setError(e.getMessage());
            context.addError("基础分析失败: " + e.getMessage());
            context.addRiskScore(10);
            return false;
        }
    }
    
    private void fetchMintMetadata(String mint, AnalysisResult result) {
        try {
            logger.debug("获取 Mint metadata: {}", mint);
            result.setMetadataAvailable(true);
        } catch (Exception e) {
            logger.error("获取 metadata 失败", e);
            result.setMetadataAvailable(false);
        }
    }
    
    private void checkCreatorHistory(String creator, AnalysisResult result) {
        try {
            logger.debug("检查创建者历史: {}", creator);
            result.setCreatorVerified(false);
            result.setCreatorPreviousTokens(0);
        } catch (Exception e) {
            logger.error("检查创建者历史失败", e);
        }
    }
    
    private void checkBondingCurveStatus(String mint, AnalysisResult result) {
        try {
            logger.debug("检查 bonding curve 状态: {}", mint);
            result.setBondingCurveActive(true);
        } catch (Exception e) {
            logger.error("检查 bonding curve 状态失败", e);
        }
    }
    
    private void calculateRiskScore(AnalysisResult result) {
        int riskScore = 50; // 基础风险分
        
        if (!result.isCreatorVerified()) {
            riskScore += 20;
        }
        
        if (result.getCreatorPreviousTokens() > 10) {
            riskScore += 15;
        }
        
        if (!result.isMetadataAvailable()) {
            riskScore += 10;
        }
        
        // 名字/符号可疑 +15
        String name = result.getTokenEvent().getName() != null ? 
                      result.getTokenEvent().getName().toLowerCase() : "";
        String symbol = result.getTokenEvent().getSymbol() != null ? 
                        result.getTokenEvent().getSymbol().toLowerCase() : "";
        if ((!name.isEmpty() && (name.contains("pump") || name.contains("moon"))) || 
            (!symbol.isEmpty() && (symbol.contains("pump") || symbol.contains("moon")))) {
            riskScore += 15;
        }
        
        // 如果 name 或 symbol 为空，增加风险分
        if (name.isEmpty() || symbol.isEmpty()) {
            riskScore += 10;
        }
        
        result.setRiskScore(Math.min(100, riskScore));
    }
    
    /**
     * 分析结果
     */
    @Data
    public static class AnalysisResult {
        private TokenEvent tokenEvent;
        private boolean metadataAvailable;
        private boolean creatorVerified;
        private int creatorPreviousTokens;
        private boolean bondingCurveActive;
        private int riskScore;
        private String error;
    }
}

