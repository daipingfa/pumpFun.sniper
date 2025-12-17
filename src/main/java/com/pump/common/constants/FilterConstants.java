package com.pump.common.constants;

/**
 * 过滤器相关常量
 */
public final class FilterConstants {
    
    private FilterConstants() {
        // 防止实例化
    }
    
    // ==================== 过滤器优先级 ====================
    
    /** Token 分析过滤器优先级 */
    public static final int ORDER_TOKEN_ANALYSIS = 10;
    
    /** 链上过滤器优先级 */
    public static final int ORDER_ON_CHAIN = 20;
    
    /** 链下过滤器优先级 */
    public static final int ORDER_OFF_CHAIN = 30;
    
    /** 策略过滤器优先级 */
    public static final int ORDER_STRATEGY = 40;
    
    /** DEX Screener 过滤器优先级 */
    public static final int ORDER_DEX_SCREENER = 50;
    
    /** 项目验证过滤器优先级 */
    public static final int ORDER_PROJECT_VERIFICATION = 60;
    
    // ==================== 风险评分阈值 ====================
    
    /** 默认最大风险评分 */
    public static final int DEFAULT_MAX_RISK_SCORE = 75;
    
    /** 风险评分上限 */
    public static final int MAX_RISK_SCORE = 100;
    
    /** 风险评分下限 */
    public static final int MIN_RISK_SCORE = 0;
    
    /** 风险评分 - 通过阈值 */
    public static final int RISK_SCORE_PASS_THRESHOLD = 60;
    
    // ==================== Creator 历史检查 ====================
    
    /** Creator 频繁发币阈值 */
    public static final int CREATOR_HIGH_TOKEN_COUNT = 10;
    
    /** Creator Rug 风险阈值 (%) */
    public static final int CREATOR_RUG_RATE_THRESHOLD = 50;
    
    /** Creator 多次发币阈值 */
    public static final int CREATOR_MULTIPLE_TOKEN_THRESHOLD = 5;
    
    // ==================== 流动性阈值 ====================
    
    /** 最小初始流动性 (SOL) */
    public static final double MIN_INITIAL_LIQUIDITY = 1.0;
    
    /** 高流动性阈值 (SOL) */
    public static final double HIGH_LIQUIDITY_THRESHOLD = 100.0;
    
    // ==================== 风险评分增量 ====================
    
    /** Creator 空地址风险增量 */
    public static final int RISK_INCREMENT_EMPTY_CREATOR = 20;
    
    /** Creator Rug 历史风险增量 */
    public static final int RISK_INCREMENT_RUG_CREATOR = 50;
    
    /** Creator 频繁发币风险增量 */
    public static final int RISK_INCREMENT_FREQUENT_CREATOR = 10;
    
    /** 低流动性风险增量 */
    public static final int RISK_INCREMENT_LOW_LIQUIDITY = 30;
    
    /** 高流动性风险增量 */
    public static final int RISK_INCREMENT_HIGH_LIQUIDITY = 5;
    
    /** Transfer Fee 风险增量 */
    public static final int RISK_INCREMENT_TRANSFER_FEE = 40;
    
    /** 卖出限制风险增量 */
    public static final int RISK_INCREMENT_SELL_RESTRICTION = 50;
    
    /** 过滤异常风险增量 */
    public static final int RISK_INCREMENT_FILTER_ERROR = 10;
    
    // ==================== RPC 请求配置 ====================
    
    /** 默认交易签名查询数量 */
    public static final int DEFAULT_SIGNATURES_LIMIT = 100;
    
    /** 检查卖出交易数量 */
    public static final int CHECK_SELL_TX_LIMIT = 10;
}

