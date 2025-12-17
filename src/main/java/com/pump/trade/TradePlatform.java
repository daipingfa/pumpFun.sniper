package com.pump.trade;

/**
 * 交易平台枚举
 */
public enum TradePlatform {
    MOCK("模拟盘", "mock"),
    OKX("OKX", "okx"),
    BINANCE("币安", "binance");
    
    private final String displayName;
    private final String code;
    
    TradePlatform(String displayName, String code) {
        this.displayName = displayName;
        this.code = code;
    }
    
    public String getDisplayName() {
        return displayName;
    }
    
    public String getCode() {
        return code;
    }
    
    public static TradePlatform fromCode(String code) {
        for (TradePlatform platform : values()) {
            if (platform.code.equalsIgnoreCase(code)) {
                return platform;
            }
        }
        return MOCK; // 默认返回模拟盘
    }
}

