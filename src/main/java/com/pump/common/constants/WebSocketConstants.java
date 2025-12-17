package com.pump.common.constants;

/**
 * WebSocket 相关常量
 */
public final class WebSocketConstants {
    
    private WebSocketConstants() {
        // 防止实例化
    }
    
    // ==================== WebSocket 端点 ====================
    
    /** Pump.fun WebSocket 地址 */
    public static final String PUMP_FUN_WS_URL = "wss://pumpportal.fun/api/data";
    
    // ==================== WebSocket 主题 ====================
    
    /** 持仓数据推送主题 */
    public static final String TOPIC_POSITIONS = "/topic/positions";
    
    /** K线数据推送主题 */
    public static final String TOPIC_KLINE = "/topic/kline";
    
    // ==================== 连接配置 ====================
    
    /** 最大重连次数 */
    public static final int MAX_RECONNECT_ATTEMPTS = 10;
    
    /** 重连等待时间（毫秒） */
    public static final long RECONNECT_WAIT_MS = 500L;
    
    /** 连接超时时间（毫秒） */
    public static final long CONNECT_TIMEOUT_MS = 5000L;
    
    // ==================== 消息类型 ====================
    
    /** 新币事件 */
    public static final String EVENT_NEW_TOKEN = "NEW_TOKEN";
    
    /** 交易事件 */
    public static final String EVENT_TRADE = "TRADE";
    
    // ==================== 订阅类型 ====================
    
    /** 订阅新币创建 */
    public static final String SUBSCRIBE_NEW_TOKEN = "subscribeNewToken";
    
    /** 订阅代币交易 */
    public static final String SUBSCRIBE_TOKEN_TRADE = "subscribeTokenTrade";
    
    /** 取消订阅代币交易 */
    public static final String UNSUBSCRIBE_TOKEN_TRADE = "unsubscribeTokenTrade";
}

