package com.pump.common.constants;

import java.math.BigDecimal;

/**
 * 交易相关常量
 */
public final class TradeConstants {
    
    private TradeConstants() {
        // 防止实例化
    }
    
    // ==================== 交易平台 ====================
    
    /** 模拟盘平台标识 */
    public static final String PLATFORM_MOCK = "MOCK";
    
    /** OKX 交易平台标识 */
    public static final String PLATFORM_OKX = "OKX";
    
    /** Binance 交易平台标识 */
    public static final String PLATFORM_BINANCE = "BINANCE";
    
    // ==================== 交易类型 ====================
    
    /** 买入类型 */
    public static final String TRADE_TYPE_BUY = "BUY";
    
    /** 卖出类型 */
    public static final String TRADE_TYPE_SELL = "SELL";
    
    // ==================== 订单前缀 ====================
    
    /** 模拟盘订单前缀 */
    public static final String ORDER_ID_PREFIX_MOCK = "MOCK_";
    
    // ==================== 手续费相关 ====================
    
    /** 默认手续费率 0.25% */
    public static final BigDecimal DEFAULT_FEE_RATE = new BigDecimal("0.0025");
    
    // ==================== 价格精度 ====================
    
    /** 价格计算精度 */
    public static final int PRICE_SCALE = 12;
    
    /** 数量计算精度 */
    public static final int AMOUNT_SCALE = 9;
    
    /** 百分比计算精度 */
    public static final int PERCENT_SCALE = 4;
    
    // ==================== 缓存时间 ====================
    
    /** 价格缓存过期时间（毫秒） */
    public static final long PRICE_CACHE_EXPIRE_MS = 1000L;
    
    /** SOL 价格缓存过期时间（毫秒） */
    public static final long SOL_PRICE_CACHE_EXPIRE_MS = 10000L;
    
    // ==================== SOL 相关 ====================
    
    /** Wrapped SOL 合约地址 */
    public static final String WRAPPED_SOL_MINT = "So11111111111111111111111111111111111111112";
    
    /** SOL 默认价格（USD） */
    public static final BigDecimal DEFAULT_SOL_PRICE_USD = new BigDecimal("150.0");
    
    // ==================== 价格变动阈值 ====================
    
    /** 价格变动阈值（0.1%） */
    public static final BigDecimal PRICE_CHANGE_THRESHOLD = new BigDecimal("0.001");
}

