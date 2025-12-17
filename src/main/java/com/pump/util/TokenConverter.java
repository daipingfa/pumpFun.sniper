package com.pump.util;

import com.google.gson.Gson;
import com.pump.api.TokenResult;
import com.pump.entity.Token;
import com.pump.listener.model.TokenEvent;
import com.pump.listener.filters.OnChainFilter;
import com.pump.listener.filters.OffChainFilter;

import java.time.Instant;
import java.util.List;

/**
 * Token 实体转换工具类
 */
public class TokenConverter {
    
    private static final Gson gson = new Gson();
    
    /**
     * 将 TokenResult 和 TokenEvent 转换为 Token 实体
     */
    public static Token toTokenEntity(TokenResult tokenResult, TokenEvent event, 
                                     OnChainFilter.OnChainResult onChainResult,
                                     OffChainFilter.OffChainResult offChainResult) {
        Token token = new Token();
        
        // 基本信息
        token.setMint(event.getMint());
        token.setName(event.getName());
        token.setSymbol(event.getSymbol());
        token.setCreator(event.getCreator());
        token.setSignature(event.getSignature());
        token.setDecimals(onChainResult != null ? onChainResult.getDecimals() : event.getDecimals());
        token.setTotalSupply(onChainResult != null ? onChainResult.getTotalSupply() : null);
        token.setTokenTimestamp(event.getTimestamp());
        token.setInitialBuy(event.getInitialBuy());
        token.setSolAmount(event.getSolAmount());
        token.setBondingCurveKey(event.getBondingCurveKey());
        token.setVTokensInBondingCurve(event.getVTokensInBondingCurve());
        token.setVSolInBondingCurve(event.getVSolInBondingCurve());
        token.setMarketCapSol(event.getMarketCapSol());
        token.setUri(event.getUri());
        token.setIsMayhemMode(event.getIsMayhemMode());
        token.setPool(event.getPool());
        
        // 风险评分
        token.setBaseRiskScore(tokenResult.getBaseRiskScore());
        token.setOnChainRiskScore(tokenResult.getOnChainRiskScore());
        token.setOffChainRiskScore(tokenResult.getOffChainRiskScore());
        token.setStrategyRiskScore(tokenResult.getStrategyRiskScore());
        token.setFinalRiskScore(tokenResult.getFinalRiskScore());
        
        // 链上分析结果
        if (onChainResult != null) {
            token.setInitialLiquidity(onChainResult.getInitialLiquidity());
            token.setSellRestricted(onChainResult.isHasSellRestriction());
            token.setTransferFeeDetected(onChainResult.getTransferFee() > 0);
            token.setTransferFeePercent(onChainResult.getTransferFee());
            token.setCreatorTokensCreated(onChainResult.getCreatorTokenCount());
            token.setCreatorRugCount(onChainResult.getCreatorRugCount());
        } else {
            token.setInitialLiquidity(tokenResult.getInitialLiquidity());
            token.setSellRestricted(tokenResult.isSellRestricted());
            token.setTransferFeeDetected(tokenResult.isTransferFeeDetected());
        }
        
        // 链下分析结果
        if (offChainResult != null) {
            token.setSocialCheckPassed(offChainResult.isSocialCheckPassed());
            token.setHasTwitter(offChainResult.isHasTwitter());
            token.setHasTelegram(offChainResult.isHasTelegram());
            token.setHasDiscord(offChainResult.isHasDiscord());
            token.setHasWebsite(offChainResult.isWebSite());
            
            // 保存社交账号 URL
            token.setTwitterUrl(offChainResult.getTwitterUrl());
            token.setTelegramUrl(offChainResult.getTelegramUrl());
            token.setDiscordUrl(offChainResult.getDiscordUrl());
            token.setWebsiteUrl(offChainResult.getWebsiteUrl());
            
            token.setHolderDistributionPassed(offChainResult.isHolderDistributionCheckPassed());
            // 解析 holderInfo 提取百分比（如果有）
            if (offChainResult.getHolderInfo() != null) {
                parseHolderInfo(offChainResult.getHolderInfo(), token);
            }
        }
        
        // 警告和错误（转换为 JSON）
        List<String> warnings = tokenResult.getWarnings();
        List<String> errors = tokenResult.getErrors();
        if (warnings != null && !warnings.isEmpty()) {
            token.setWarnings(gson.toJson(warnings));
        }
        if (errors != null && !errors.isEmpty()) {
            token.setErrors(gson.toJson(errors));
        }
        
        // 检测时间
        if (tokenResult.getDetectedAt() != null) {
            token.setDetectedAt(tokenResult.getDetectedAt().toString());
        }
        
        return token;
    }
    
    /**
     * 解析持币分布信息
     */
    private static void parseHolderInfo(String holderInfo, Token token) {
        // 格式: "holders top1=15.50% top10=45.20% (sample=50)"
        try {
            if (holderInfo.contains("top1=")) {
                String top1Str = holderInfo.substring(holderInfo.indexOf("top1=") + 5);
                top1Str = top1Str.substring(0, top1Str.indexOf("%"));
                token.setHolderTop1Percent(Double.parseDouble(top1Str.trim()));
            }
            if (holderInfo.contains("top10=")) {
                String top10Str = holderInfo.substring(holderInfo.indexOf("top10=") + 6);
                top10Str = top10Str.substring(0, top10Str.indexOf("%"));
                token.setHolderTop10Percent(Double.parseDouble(top10Str.trim()));
            }
        } catch (Exception e) {
            // 解析失败，忽略
        }
    }
}

