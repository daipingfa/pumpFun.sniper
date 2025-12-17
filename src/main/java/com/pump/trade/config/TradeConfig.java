package com.pump.trade.config;

import com.pump.trade.TradePlatform;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 交易配置
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "trade")
public class TradeConfig {
    
    /**
     * 当前使用的交易平台
     */
    private TradePlatform currentPlatform = TradePlatform.MOCK;
    
    /**
     * 自动交易策略配置
     */
    private StrategyConfig strategy = new StrategyConfig();

    @Data
    public static class StrategyConfig {
        /**
         * 是否开启自动交易
         */
        private boolean enabled = true;

        /**
         * 价格查询源
         * PUMPFUN (官方, 默认), DEXSCREENER, JUPITER,OKX
         */
        private String priceSource = "DEXSCREENER";

        /**
         * 单笔交易金额（SOL）
         * 假设 5U 约等于 0.03 SOL (按 SOL=150U 估算)，这里默认设为 0.05
         */
        private String tradeAmount = "5";

        /**
         * 最小保留余额（SOL）
         * 低于此余额不进行新交易
         */
        private String minBalance = "0.1";

        /**
         * 最大同时持仓数量
         */
        private int maxConcurrentTrades = 5;

        /**
         * 最大监控数量（持仓 + 波动性观察队列）
         * 限制此数量以避免价格查询请求过于频繁
         */
        private int maxMonitoringItems = 5;

        /**
         * 止盈百分比（例如 50 表示 50%）
         */
        private double takeProfitPercent = 50.0;

        /**
         * 止损百分比（例如 -20 表示亏损20%卖出，可选）
         */
        private double stopLossPercent = -20.0;

        /**
         * 价格停滞超时时间（秒）
         * 如果价格在此时间内没有变化，触发卖出
         * 默认 300秒 (5分钟)
         */
        private long priceChangeTimeoutSeconds = 40;

        /**
         * 是否启用多因子趋势评分止盈模型
         * 如果启用，将取代简单的固定止盈
         */
        private boolean enableTrendScore = true;
        
        /**
         * 是否启用 WebSocket 实时价格更新
         * 如果开启，将使用 WS 推送的价格更新缓存，减少 API 调用
         */
        private boolean enableWsPrice = true;

        /**
         * 滚仓模式：是否开启
         * 当总收益率超过一定比例时，自动切换为按余额百分比下单
         */
        private boolean enableCompoundMode = false;
        
        /**
         * 滚仓触发阈值（%）
         * 例如 50 表示总收益率超过 50% 时触发
         */
        private double compoundTriggerProfitPercent = 50.0;
        
        /**
         * 滚仓单笔投入比例（%）
         * 触发后，每笔交易投入当前余额的多少百分比
         * 例如 20 表示投入 20% 的余额
         */
        private double compoundTradePercent = 20.0;
    }
    
    /**
     * 模拟盘配置
     */
    private MockConfig mock = new MockConfig();
    
    @Data
    public static class MockConfig {
        /**
         * 初始资金（SOL）
         */
        private String initialBalance = "100";
        
        /**
         * 手续费率（0.25%）
         */
        private String feeRate = "0.0025";
    }
    
    /**
     * OKX 配置
     */
    private OkxConfig okx = new OkxConfig();
    
    @Data
    public static class OkxConfig {
        private String apiKey;
        private String secretKey;
        private String passphrase;
        private String chainIndex = "501"; // Solana Chain Index
        private boolean sandbox = false; // Web3 API usually production
        private String baseUrl = "https://web3.okx.com"; // Default to Web3 API
    }
    
    /**
     * 币安配置
     */
    private BinanceConfig binance = new BinanceConfig();
    
    @Data
    public static class BinanceConfig {
        private String apiKey;
        private String secretKey;
        private boolean testnet = true; // 是否使用测试网
    }
}

