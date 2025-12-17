package com.pump.trade;

/**
 * 交易类型枚举
 */
public enum TradeType {
    BUY("买入"),
    SELL("卖出");
    
    private final String displayName;
    
    TradeType(String displayName) {
        this.displayName = displayName;
    }
    
    public String getDisplayName() {
        return displayName;
    }
}

