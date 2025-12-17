package com.pump.trade;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 交易服务接口
 * 支持多种交易平台：模拟盘、OKX、币安等
 */
public interface TradeService {
    
    /**
     * 获取交易平台类型
     */
    TradePlatform getPlatform();
    
    /**
     * 买入代币
     * @param tokenMint 代币合约地址
     * @param solAmount 使用的 SOL 数量
     * @return 交易结果
     */
    CompletableFuture<TradeResult> buy(String tokenMint, BigDecimal solAmount);
    
    /**
     * 卖出代币
     * @param tokenMint 代币合约地址
     * @param tokenAmount 卖出的代币数量（null表示全部卖出）
     * @return 交易结果
     */
    CompletableFuture<TradeResult> sell(String tokenMint, BigDecimal tokenAmount);
    
    /**
     * 查询持仓
     * @param tokenMint 代币合约地址（null表示查询所有持仓）
     * @return 持仓信息
     */
    CompletableFuture<Position> getPosition(String tokenMint);
    
    /**
     * 查询所有持仓
     */
    CompletableFuture<List<Position>> getAllPositions();
    
    /**
     * 查询账户余额
     * @return 账户余额（SOL）
     */
    CompletableFuture<BigDecimal> getBalance();
    
    /**
     * 查询交易历史
     * @param tokenMint 代币合约地址（null表示查询所有）
     * @param tradeType 交易类型 ("BUY", "SELL", 或 null/empty 表示所有)
     * @param profitFilter 盈亏筛选 (0:所有, 1:盈利, 2:亏损)
     * @param limit 限制数量
     * @return 交易记录列表
     */
    CompletableFuture<List<TradeRecord>> getTradeHistory(String tokenMint, String tradeType, int profitFilter, int limit);
    
    // 兼容旧方法
    default CompletableFuture<List<TradeRecord>> getTradeHistory(String tokenMint, int profitFilter, int limit) {
        return getTradeHistory(tokenMint, null, profitFilter, limit);
    }
    
    // 兼容旧方法
    default CompletableFuture<List<TradeRecord>> getTradeHistory(String tokenMint, int limit) {
        return getTradeHistory(tokenMint, null, 0, limit);
    }
    
    /**
     * 获取代币当前价格
     * @param tokenMint 代币合约地址
     * @return 价格（SOL）
     */
    CompletableFuture<BigDecimal> getPrice(String tokenMint);
    
    /**
     * 检查是否可用
     */
    boolean isAvailable();
}

