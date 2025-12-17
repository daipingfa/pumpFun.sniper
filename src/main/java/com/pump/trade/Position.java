package com.pump.trade;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;

/**
 * 持仓信息
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Position {
    private String tokenMint; // 代币合约地址
    private String tokenSymbol; // 代币符号
    private String tokenName; // 代币名称
    private BigDecimal amount; // 持仓数量
    private BigDecimal avgPrice; // 平均成本价
    private BigDecimal currentPrice; // 当前价格
    private BigDecimal totalCost; // 总成本
    private BigDecimal marketValue; // 当前市值
    private BigDecimal profitLoss; // 盈亏金额
    private BigDecimal profitLossPercent; // 盈亏百分比
    private BigDecimal unrealizedPnl; // 未实现盈亏
    private long entryTime; // 建仓时间戳 (ms)
    
    // 动态止盈相关字段
    private BigDecimal highestPrice; // 持仓期间最高价格 (用于追踪止盈)
    private double trendScore; // 当前趋势评分 (0-100)
    
    // 价格停滞监控字段
    private long lastPriceUpdateTime; // 上一次价格变动的时间戳
    private BigDecimal lastRecordedPrice; // 上一次记录的价格
    
    // 价格历史 (用于计算趋势因子)，仅保留最近 N 个点
    @Builder.Default
    private List<PricePoint> priceHistory = new CopyOnWriteArrayList<>();

    // 防止重复卖出标记
    private volatile boolean selling = false;
    
    @Data
    @AllArgsConstructor
    public static class PricePoint {
        private BigDecimal price;
        private long timestamp;
        private long volume; // 简单的成交量/成交次数模拟，或者如果API不支持则为0
    }
}

