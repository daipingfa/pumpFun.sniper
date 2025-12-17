package com.pump.util;

import com.pump.entity.AllToken;
import com.pump.listener.model.TokenEvent;

/**
 * AllToken 实体转换工具类
 */
public class AllTokenConverter {
    
    /**
     * 将 TokenEvent 转换为 AllToken 实体
     */
    public static AllToken toAllTokenEntity(TokenEvent event) {
        AllToken token = new AllToken();
        
        // 基本信息
        token.setMint(event.getMint());
        token.setName(event.getName());
        token.setSymbol(event.getSymbol());
        token.setCreator(event.getCreator());
        token.setSignature(event.getSignature());
        token.setTxType(event.getTxType());
        token.setTraderPublicKey(event.getTraderPublicKey());
        token.setDecimals(event.getDecimals());
        token.setInitialBuy(event.getInitialBuy());
        token.setSolAmount(event.getSolAmount());
        token.setBondingCurveKey(event.getBondingCurveKey());
        token.setVTokensInBondingCurve(event.getVTokensInBondingCurve());
        token.setVSolInBondingCurve(event.getVSolInBondingCurve());
        token.setMarketCapSol(event.getMarketCapSol());
        token.setBuyingPower(event.getBuyingPower());
        token.setCurveStatus(event.getCurveStatus());
        token.setUri(event.getUri());
        token.setIsMayhemMode(event.getIsMayhemMode());
        token.setPool(event.getPool());
        token.setTokenTimestamp(event.getTimestamp());
        
        // 初始状态：未通过筛选
        token.setPassedFilter(false);
        token.setFilterRiskScore(null);
        token.setFilterRejectReason(null);
        
        return token;
    }
    
    /**
     * 更新筛选结果到 AllToken
     */
    public static void updateFilterResult(AllToken token, boolean passed, Integer riskScore, String rejectReason) {
        token.setPassedFilter(passed);
        token.setFilterRiskScore(riskScore);
        token.setFilterRejectReason(rejectReason);
    }
}

