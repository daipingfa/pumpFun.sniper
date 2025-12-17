package com.pump.trade;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.pump.common.constants.TradeConstants;
import com.pump.common.constants.WebSocketConstants;
import com.pump.entity.MockPosition;
import com.pump.entity.TradeOrder;
import com.pump.listener.PumpFunWebSocketListener;
import com.pump.mapper.MockPositionMapper;
import com.pump.mapper.TradeOrderMapper;
import com.pump.service.TrendScoreService;
import com.pump.trade.config.TradeConfig;
import lombok.extern.slf4j.Slf4j;
import lombok.Data;
import lombok.AllArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * 模拟交易服务实现
 */
@Slf4j
@Service
public class MockTradeService implements TradeService {
    
    private final PriceService priceService;
    private final BalanceService balanceService;
    private final TradeBalanceSnapshotService snapshotService;
    private final TrendScoreService trendScoreService; // Injected
    private final PumpFunWebSocketListener wsListener; // Injected
    private final TradeConfig tradeConfig;
    private final TradeOrderMapper tradeOrderMapper;
    private final MockPositionMapper mockPositionMapper;
    private final SimpMessagingTemplate messagingTemplate;
    private final AnalysisService analysisService;
    
    @Qualifier("sniperExecutor")
    private final Executor sniperExecutor;

    @Qualifier("dbExecutor")
    private final Executor dbExecutor;
    
    // 模拟持仓：tokenMint -> Position
    private final Map<String, Position> positions = new ConcurrentHashMap<>();

    // 正在进行的自动买入数量（用于并发控制）
    private final AtomicInteger pendingBuys = new AtomicInteger(0);
    
    public MockTradeService(
            PriceService priceService, 
            BalanceService balanceService,
            @Lazy TradeBalanceSnapshotService snapshotService,
            TrendScoreService trendScoreService, // Added
            PumpFunWebSocketListener wsListener, // Added
            TradeConfig tradeConfig,
            TradeOrderMapper tradeOrderMapper,
            MockPositionMapper mockPositionMapper,
            SimpMessagingTemplate messagingTemplate,
            AnalysisService analysisService,
            @Qualifier("sniperExecutor") Executor sniperExecutor,
            @Qualifier("dbExecutor") Executor dbExecutor) {
        this.priceService = priceService;
        this.balanceService = balanceService;
        this.snapshotService = snapshotService;
        this.trendScoreService = trendScoreService;
        this.wsListener = wsListener;
        this.tradeConfig = tradeConfig;
        // ... existing assignments ...
        this.tradeOrderMapper = tradeOrderMapper;
        this.mockPositionMapper = mockPositionMapper;
        this.messagingTemplate = messagingTemplate;
        this.analysisService = analysisService;
        this.sniperExecutor = sniperExecutor;
        this.dbExecutor = dbExecutor;
    }
    
    /**
     * 初始化：从数据库重建持仓
     */
    @PostConstruct
    public void init() {
        log.info("正在从数据库加载模拟持仓...");
        try {
            // 直接从 mock_position 表加载，不再从 trade_order 重演
            List<MockPosition> dbPositions = mockPositionMapper.selectList(null);
            
            for (MockPosition dbPos : dbPositions) {
                long entryTime = System.currentTimeMillis();
                if (dbPos.getCreateTime() != null) {
                    entryTime = dbPos.getCreateTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
                }
                
                Position pos = Position.builder()
                        .tokenMint(dbPos.getTokenMint())
                        .tokenSymbol(dbPos.getTokenSymbol())
                        .amount(dbPos.getAmount())
                        .avgPrice(dbPos.getAvgPrice())
                        .totalCost(dbPos.getTotalCost())
                        .currentPrice(dbPos.getAvgPrice()) // 初始使用成本价，稍后 monitorPositions 会更新
                        .lastRecordedPrice(dbPos.getAvgPrice())
                        .lastPriceUpdateTime(System.currentTimeMillis())
                        .entryTime(entryTime)
                        .build();
                positions.put(dbPos.getTokenMint(), pos);
            }
            
            log.info("持仓加载完成，当前持仓数: {}", positions.size());
            positions.forEach((mint, pos) -> 
                log.debug("  - {} : {} (均价: {})", mint, pos.getAmount(), pos.getAvgPrice()));
            
            // 恢复订阅：将持仓代币加入 WebSocket 交易订阅
            // 注意：这里需要确保 wsListener 已注入且非空
            // 且 WebSocket 连接可能在 init 时尚未建立完全（异步连接）
            // 但 wsListener.subscribeToTokenTrade 会缓存订阅请求，待连接建立后自动发送
            if (!positions.isEmpty() && wsListener != null) {
                // 使用异步执行，避免阻塞 init 过程
                CompletableFuture.runAsync(() -> {
                    try {
                        // 稍微延迟一下，等待 WS 连接建立 (如果是首次启动)
                        Thread.sleep(2000); 
                        List<String> mints = new ArrayList<>(positions.keySet());
                        log.info("📡 初始化恢复订阅：监控 {} 个持仓代币的实时价格...", mints.size());
                        wsListener.subscribeToTokenTrade(mints);
                    } catch (Exception e) {
                        log.warn("恢复订阅失败", e);
                    }
                }, sniperExecutor);
            }
                
        } catch (Exception e) {
            log.error("加载持仓失败", e);
        }
    }
    
    @Override
    public TradePlatform getPlatform() {
        return TradePlatform.MOCK;
    }
    
    @Override
    public CompletableFuture<TradeResult> buy(String tokenMint, BigDecimal solAmount) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                // 1. 检查余额
                BigDecimal balance = balanceService.getBalance().join();
                if (balance.compareTo(solAmount) < 0) {
                    return TradeResult.builder()
                            .success(false)
                            .tokenMint(tokenMint)
                            .tradeType(TradeType.BUY)
                            .amount(solAmount)
                            .errorMessage("余额不足：当前余额 " + balance + " SOL，需要 " + solAmount + " SOL")
                            .build();
                }
                
                // 2. 获取当前价格
                BigDecimal price = priceService.getPrice(tokenMint);
                if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
                    return TradeResult.builder()
                            .success(false)
                            .tokenMint(tokenMint)
                            .tradeType(TradeType.BUY)
                            .errorMessage("无法获取代币价格")
                            .build();
                }
                
                // 3. 计算手续费
                BigDecimal fee = solAmount.multiply(TradeConstants.DEFAULT_FEE_RATE);
                BigDecimal actualAmount = solAmount.subtract(fee);
                
                // 4. 计算可买入的代币数量
                BigDecimal tokenAmount = actualAmount.divide(price, 9, RoundingMode.DOWN);
                
                // 5. 扣除余额 (BalanceService 应该是线程安全的)
                balanceService.deductBalance(solAmount).join();
                
                // 6. 更新持仓（内存优先，使用 compute 原子更新）
                final Position[] currentPosHolder = new Position[1];
                positions.compute(tokenMint, (k, existing) -> {
                    if (existing == null) {
                        Position newPos = Position.builder()
                                .tokenMint(tokenMint)
                                .amount(tokenAmount)
                                .avgPrice(solAmount.divide(tokenAmount, 9, RoundingMode.HALF_UP)) // 含费均价
                                .totalCost(solAmount) // 含费总成本
                                .currentPrice(price)
                                .lastRecordedPrice(price)
                                .lastPriceUpdateTime(System.currentTimeMillis())
                                .entryTime(System.currentTimeMillis())
                                .build();
                        currentPosHolder[0] = newPos;
                        return newPos;
                    } else {
                        BigDecimal newTotalAmount = existing.getAmount().add(tokenAmount);
                        BigDecimal newTotalCost = existing.getTotalCost().add(solAmount); // 累加含费总成本
                        BigDecimal newAvgPrice = newTotalCost.divide(newTotalAmount, 9, RoundingMode.HALF_UP);
                        
                        existing.setAmount(newTotalAmount);
                        existing.setAvgPrice(newAvgPrice);
                        existing.setTotalCost(newTotalCost);
                        // 更新最新价格和时间，防止买入后立即触发停滞卖出
                        existing.setLastRecordedPrice(price);
                        existing.setLastPriceUpdateTime(System.currentTimeMillis());
                        
                        currentPosHolder[0] = existing;
                        return existing;
                    }
                });
                
                Position currentPos = currentPosHolder[0];
                String orderId = TradeConstants.ORDER_ID_PREFIX_MOCK + System.currentTimeMillis() + "_" + UUID.randomUUID().toString().substring(0, 8);
                BigDecimal balanceAfter = balanceService.getBalance().join();

                // 7. 异步落库 (Fire and Forget)
                dbExecutor.execute(() -> {
                    try {
                        // 更新 MockPosition 表
                        LambdaQueryWrapper<MockPosition> dbQuery = new LambdaQueryWrapper<>();
                        dbQuery.eq(MockPosition::getTokenMint, tokenMint);
                        MockPosition dbPosition = mockPositionMapper.selectOne(dbQuery);
                        
                        if (dbPosition == null) {
                            dbPosition = new MockPosition();
                            dbPosition.setTokenMint(tokenMint);
                            dbPosition.setAmount(currentPos.getAmount());
                            dbPosition.setAvgPrice(currentPos.getAvgPrice());
                            dbPosition.setTotalCost(currentPos.getTotalCost());
                            mockPositionMapper.insert(dbPosition);
                        } else {
                            dbPosition.setAmount(currentPos.getAmount());
                            dbPosition.setAvgPrice(currentPos.getAvgPrice());
                            dbPosition.setTotalCost(currentPos.getTotalCost());
                            mockPositionMapper.updateById(dbPosition);
                        }
                        
                        // 插入 TradeOrder 表
                        TradeOrder tradeOrder = new TradeOrder();
                        tradeOrder.setOrderId(orderId);
                        tradeOrder.setBatchId(analysisService.getCurrentBatchId()); // Set Batch ID
                        tradeOrder.setTokenMint(tokenMint);
                        tradeOrder.setTradeType("BUY");
                        tradeOrder.setAmount(tokenAmount);
                        tradeOrder.setPrice(currentPos.getAvgPrice()); // 使用持仓均价记录，确保后续计算准确
                        tradeOrder.setTotalCost(actualAmount);
                        tradeOrder.setFee(fee);
                        tradeOrder.setPlatform("MOCK");
                        tradeOrder.setSuccess(true);
                        tradeOrder.setBalanceAfter(balanceAfter);
                        tradeOrderMapper.insert(tradeOrder);
                        
                    } catch (Exception e) {
                        log.error("异步保存买入交易数据失败: {}", tokenMint, e);
                    }
                });
                
                // 8. 更新持仓的当前价格 (仅更新内存)
                updatePositionPrice(tokenMint);
                
                // 订阅该代币的 WS 交易事件，以获取实时价格
                if (wsListener != null) {
                    wsListener.subscribeToTokenTrade(Collections.singletonList(tokenMint));
                }
                
                log.info("✅ 模拟买入成功(异步落库): {} 个代币 ({} SOL), 价格: {} SOL", 
                        tokenAmount, actualAmount, price);
                
                // 9. 触发K线更新
                triggerKlineUpdate();
                
                return TradeResult.builder()
                        .success(true)
                        .orderId(orderId)
                        .tokenMint(tokenMint)
                        .tradeType(TradeType.BUY)
                        .amount(tokenAmount)
                        .price(price)
                        .totalCost(actualAmount)
                        .fee(fee)
                        .timestamp(LocalDateTime.now())
                        .balanceAfter(balanceAfter)
                        .build();
                        
            } catch (Exception e) {
                log.error("模拟买入失败: {}", tokenMint, e);
                return TradeResult.builder()
                        .success(false)
                        .tokenMint(tokenMint)
                        .tradeType(TradeType.BUY)
                        .errorMessage("交易失败: " + e.getMessage())
                        .build();
            }
        }, sniperExecutor);
    }
    
    @Override
    public CompletableFuture<TradeResult> sell(String tokenMint, BigDecimal tokenAmount) {
        // 0. 防重检查 (同步)
        Position existingPos = positions.get(tokenMint);
        if (existingPos != null) {
            synchronized (existingPos) {
                if (existingPos.isSelling()) {
                    log.warn("⚠️ 忽略重复卖出请求: {}", tokenMint);
                    return CompletableFuture.completedFuture(
                            TradeResult.builder()
                                    .success(false)
                                    .tokenMint(tokenMint)
                                    .tradeType(TradeType.SELL)
                                    .errorMessage("该代币正在卖出中，请勿重复提交")
                                    .build()
                    );
                }
                existingPos.setSelling(true);
            }
        }

        return CompletableFuture.supplyAsync(() -> {
            try {
                // 1. 检查持仓 (Read from map)
                Position position = positions.get(tokenMint);
                if (position == null) {
                    return TradeResult.builder()
                            .success(false)
                            .tokenMint(tokenMint)
                            .tradeType(TradeType.SELL)
                            .errorMessage("没有该代币的持仓")
                            .build();
                }
                
                // 2. 确定卖出数量
                BigDecimal sellAmount = (tokenAmount == null || tokenAmount.compareTo(position.getAmount()) > 0) 
                        ? position.getAmount() : tokenAmount;
                
                if (sellAmount.compareTo(BigDecimal.ZERO) <= 0) {
                    return TradeResult.builder()
                            .success(false)
                            .tokenMint(tokenMint)
                            .tradeType(TradeType.SELL)
                            .errorMessage("卖出数量必须大于0")
                            .build();
                }
                
                // 3. 获取当前价格
                BigDecimal price = priceService.getPrice(tokenMint);
                if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
                    return TradeResult.builder()
                            .success(false)
                            .tokenMint(tokenMint)
                            .tradeType(TradeType.SELL)
                            .errorMessage("无法获取代币价格")
                            .build();
                }
                
                // 4. 计算卖出得到的 SOL
                BigDecimal totalSol = sellAmount.multiply(price);
                BigDecimal fee = totalSol.multiply(TradeConstants.DEFAULT_FEE_RATE);
                BigDecimal actualSol = totalSol.subtract(fee);
                
                // 5. 增加余额
                balanceService.addBalance(actualSol).join();
                BigDecimal newBalance = balanceService.getBalance().join();
                
                // 6. 更新持仓 (内存原子更新)
                final Position[] updatedPosHolder = new Position[1]; // [0] = null means deleted
                final boolean[] isDeletedHolder = new boolean[1];
                final Position originalPos = position; // Capture for profit calc
                
                positions.compute(tokenMint, (k, existing) -> {
                     if (existing == null) {
                         isDeletedHolder[0] = true; // 已不存在，标记为删除以防NPE
                         return null; 
                     }
                     
                     BigDecimal remaining = existing.getAmount().subtract(sellAmount);
                     if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
                         isDeletedHolder[0] = true;
                         return null; // Remove from map
                     } else {
                         // Partial sell
                         BigDecimal costRatio = sellAmount.divide(existing.getAmount(), 9, RoundingMode.HALF_UP);
                         BigDecimal soldCost = existing.getTotalCost().multiply(costRatio);
                         BigDecimal newTotalCost = existing.getTotalCost().subtract(soldCost);
                         
                         existing.setAmount(remaining);
                         existing.setTotalCost(newTotalCost);
                         updatedPosHolder[0] = existing;
                         return existing;
                     }
                });
                
                // 7. 计算盈亏
                BigDecimal profit = null;
                BigDecimal profitPercent = null;
                if (originalPos.getTotalCost().compareTo(BigDecimal.ZERO) > 0) {
                    // 使用成本占比计算卖出部分的成本 (TotalCost 已经是含费成本)
                    BigDecimal costRatio = sellAmount.divide(originalPos.getAmount(), 9, RoundingMode.HALF_UP);
                    BigDecimal sellCost = originalPos.getTotalCost().multiply(costRatio);
                    
                    profit = actualSol.subtract(sellCost); // 净卖出额 - 卖出部分的含费成本 = 净利润
                    
                    if (sellCost.compareTo(BigDecimal.ZERO) > 0) {
                         profitPercent = profit.divide(sellCost, 4, RoundingMode.HALF_UP).multiply(new BigDecimal("100"));
                    }
                }
                
                String orderId = TradeConstants.ORDER_ID_PREFIX_MOCK + System.currentTimeMillis() + "_" + UUID.randomUUID().toString().substring(0, 8);
                
                // Capture values for lambda
                final BigDecimal finalProfit = profit;
                final BigDecimal finalProfitPercent = profitPercent;

                // 8. 异步落库
                dbExecutor.execute(() -> {
                    try {
                        if (isDeletedHolder[0]) {
                            // Delete
                             LambdaQueryWrapper<MockPosition> dbQuery = new LambdaQueryWrapper<>();
                             dbQuery.eq(MockPosition::getTokenMint, tokenMint);
                             mockPositionMapper.delete(dbQuery);
                        } else {
                            // Update
                             Position p = updatedPosHolder[0];
                             LambdaQueryWrapper<MockPosition> dbQuery = new LambdaQueryWrapper<>();
                             dbQuery.eq(MockPosition::getTokenMint, tokenMint);
                             MockPosition dbPos = mockPositionMapper.selectOne(dbQuery);
                             if (dbPos != null) {
                                 dbPos.setAmount(p.getAmount());
                                 dbPos.setTotalCost(p.getTotalCost());
                                 mockPositionMapper.updateById(dbPos);
                             }
                        }
                        
                        // Insert Order
                        TradeOrder tradeOrder = new TradeOrder();
                        tradeOrder.setOrderId(orderId);
                        tradeOrder.setBatchId(analysisService.getCurrentBatchId()); // Set Batch ID
                        tradeOrder.setTokenMint(tokenMint);
                        tradeOrder.setTradeType("SELL");
                        tradeOrder.setAmount(sellAmount);
                        tradeOrder.setPrice(price);
                        tradeOrder.setTotalCost(actualSol);
                        tradeOrder.setFee(fee);
                        tradeOrder.setPlatform("MOCK");
                        tradeOrder.setSuccess(true);
                        tradeOrder.setBalanceAfter(newBalance);
                        tradeOrder.setProfit(finalProfit);
                        tradeOrder.setProfitPercent(finalProfitPercent);
                        tradeOrderMapper.insert(tradeOrder);
                        
                    } catch (Exception e) {
                        log.error("异步保存卖出交易数据失败: {}", tokenMint, e);
                    }
                });
                
                // 9. 更新剩余持仓价格 (if valid)
                if (!isDeletedHolder[0]) {
                    updatePositionPrice(tokenMint);
                } else {
                    // 如果持仓已全部卖出，尝试取消 WS 订阅以节省资源
                    if (wsListener != null) {
                        wsListener.unsubscribeTokenTrade(tokenMint);
                    }
                }
                
                log.info("✅ 模拟卖出成功(异步): {} 个代币, 获得 {} SOL, 价格: {} SOL", 
                        sellAmount, actualSol, price);
                
                triggerKlineUpdate();
                
                return TradeResult.builder()
                        .success(true)
                        .orderId(orderId)
                        .tokenMint(tokenMint)
                        .tradeType(TradeType.SELL)
                        .amount(sellAmount)
                        .price(price)
                        .totalCost(actualSol)
                        .fee(fee)
                        .timestamp(LocalDateTime.now())
                        .balanceAfter(newBalance)
                        .build();

            } catch (Exception e) {
                log.error("模拟卖出失败: {}", tokenMint, e);
                return TradeResult.builder()
                        .success(false)
                        .tokenMint(tokenMint)
                        .tradeType(TradeType.SELL)
                        .errorMessage("交易失败: " + e.getMessage())
                        .build();
            } finally {
                // 无论成功失败，如果持仓还在（部分卖出或卖出失败），需要重置 selling 状态
                Position p = positions.get(tokenMint);
                if (p != null) {
                    synchronized (p) {
                        p.setSelling(false);
                    }
                }
            }
        }, sniperExecutor);
    }
    
    @Override
    public CompletableFuture<Position> getPosition(String tokenMint) {
        return CompletableFuture.supplyAsync(() -> {
            Position position = positions.get(tokenMint);
            if (position != null) {
                updatePositionPrice(tokenMint);
            }
            return position;
        }, sniperExecutor);
    }
    
    @Override
    public CompletableFuture<List<Position>> getAllPositions() {
        return CompletableFuture.supplyAsync(() -> {
            // 更新所有持仓的当前价格
            positions.keySet().forEach(this::updatePositionPrice);
            return new ArrayList<>(positions.values());
        }, sniperExecutor);
    }
    
    @Override
    public CompletableFuture<BigDecimal> getBalance() {
        return balanceService.getBalance();
    }
    
    @Override
    public CompletableFuture<List<TradeRecord>> getTradeHistory(String tokenMint, String tradeType, int profitFilter, int limit) {
        return CompletableFuture.supplyAsync(() -> {
            // 从数据库查询
            com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<TradeOrder> query = 
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<>();
            
            if (tokenMint != null && !tokenMint.isEmpty()) {
                // 支持模糊搜索 Mint 或 Symbol
                query.and(wrapper -> 
                    wrapper.like(TradeOrder::getTokenMint, tokenMint)
                           .or()
                           .like(TradeOrder::getTokenSymbol, tokenMint)
                );
            }
            if (tradeType != null && !tradeType.isEmpty() && !"ALL".equalsIgnoreCase(tradeType)) {
                query.eq(TradeOrder::getTradeType, tradeType);
            }
            
            query.eq(TradeOrder::getPlatform, "MOCK");
            
            // 盈亏筛选
            if (profitFilter == 1) { // 盈利
                query.eq(TradeOrder::getTradeType, "SELL");
                query.gt(TradeOrder::getProfit, 0);
            } else if (profitFilter == 2) { // 亏损
                query.eq(TradeOrder::getTradeType, "SELL");
                query.lt(TradeOrder::getProfit, 0);
            }
            
            query.orderByDesc(TradeOrder::getCreateTime);
            query.last("LIMIT " + (limit > 0 ? limit : 100));
            
            List<TradeOrder> orders = tradeOrderMapper.selectList(query);
            
            // 转换为 TradeRecord
            return orders.stream().map(order -> TradeRecord.builder()
                    .orderId(order.getOrderId())
                    .tokenMint(order.getTokenMint())
                    .tokenSymbol(order.getTokenSymbol())
                    .tradeType(TradeType.valueOf(order.getTradeType()))
                    .amount(order.getAmount())
                    .price(order.getPrice())
                    .totalCost(order.getTotalCost())
                    .fee(order.getFee())
                    .timestamp(order.getCreateTime())
                    .platform(TradePlatform.MOCK)
                    .profit(order.getProfit())
                    .profitPercent(order.getProfitPercent())
                    .build())
            .collect(Collectors.toList());
        });
    }

    @Override
    public CompletableFuture<List<TradeRecord>> getTradeHistory(String tokenMint, int limit) {
        return getTradeHistory(tokenMint, 0, limit);
    }
    
    @Override
    public CompletableFuture<BigDecimal> getPrice(String tokenMint) {
        return CompletableFuture.supplyAsync(() -> priceService.getPrice(tokenMint), sniperExecutor);
    }
    
    @Override
    public boolean isAvailable() {
        return true; // 模拟盘始终可用
    }
    
    /**
     * 清空交易历史
     */
    public CompletableFuture<Void> clearHistory() {
        return CompletableFuture.runAsync(() -> {
            try {
                // 删除模拟盘的交易记录
                com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<TradeOrder> query = 
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<>();
                query.eq(TradeOrder::getPlatform, "MOCK");
                tradeOrderMapper.delete(query);
                
                log.info("已清空模拟盘交易历史");
            } catch (Exception e) {
                log.error("清空交易历史失败", e);
                throw new RuntimeException("清空历史失败", e);
            }
        });
    }
    
    /**
     * 尝试自动买入
     */
    /**
     * 尝试自动买入
     */
    public void tryAutoBuy(String tokenMint) {
        TradeConfig.StrategyConfig strategy = tradeConfig.getStrategy();
        if (!strategy.isEnabled()) {
            return;
        }
        
        log.info("🤖 [AUTO-BUY-CHECK] 收到自动买入请求: {}", tokenMint);
        
        // 1. 检查总监控限制 (持仓)
        int currentPositions = positions.size();
        if (currentPositions >= strategy.getMaxMonitoringItems()) {
            log.info("达到最大监控限制 (持仓:{})，跳过: {}",
                    currentPositions, strategy.getMaxMonitoringItems(), tokenMint);
            return;
        }

        // 2. 检查是否已持有
        if (positions.containsKey(tokenMint)) {
            log.info("已持有该代币，跳过: {}", tokenMint);
            return;
        }

        // 3. 订阅 WebSocket 交易信息以获得实时价格
        if (wsListener != null) {
            wsListener.subscribeToTokenTrade(Collections.singletonList(tokenMint));
        }

        // 4. 直接执行自动买入 (移除波动性等待)
        executeAutoBuy(tokenMint);
    }

    /**
     * 执行真正的买入逻辑 (私有方法，供 volatility check 通过后调用)
     */
    private void executeAutoBuy(String tokenMint) {
        TradeConfig.StrategyConfig strategy = tradeConfig.getStrategy();
        
        // 再次检查并发限制
        int currentPositions = positions.size();
        int pending = pendingBuys.get();
        if (currentPositions + pending >= strategy.getMaxConcurrentTrades()) {
            log.info("达到最大持仓限制，取消等待中的买入: {}", tokenMint);
            return;
        }
        
        // 占用名额 (volatility check remove 时已 decrement，需重新 increment)
        pendingBuys.incrementAndGet();
        
        CompletableFuture.runAsync(() -> {
            boolean buyCalled = false;
            try {
                // 检查余额
                BigDecimal balance = balanceService.getBalance().join();
                BigDecimal minBalance = new BigDecimal(strategy.getMinBalance());
                
                // 默认固定金额
                BigDecimal tradeAmount = new BigDecimal(strategy.getTradeAmount());
                
                // --- 滚仓逻辑 Start ---
                if (strategy.isEnableCompoundMode()) {
                    try {
                        com.pump.trade.AnalysisService.BatchAnalysisResult stats = analysisService.analyzeBatch(analysisService.getCurrentBatchId());
                        if (stats != null) {
                            BigDecimal initialAssets = stats.getInitialTotalAssets();
                            if (initialAssets != null && initialAssets.compareTo(BigDecimal.ZERO) > 0) {
                                BigDecimal positionsValue = positions.values().stream()
                                    .map(Position::getMarketValue)
                                    .filter(Objects::nonNull)
                                    .reduce(BigDecimal.ZERO, BigDecimal::add);
                                BigDecimal currentTotalAssets = balance.add(positionsValue);
                                
                                BigDecimal profitPercent = currentTotalAssets.subtract(initialAssets)
                                    .divide(initialAssets, 4, RoundingMode.HALF_UP)
                                    .multiply(new BigDecimal("100"));
                                    
                                if (profitPercent.doubleValue() >= strategy.getCompoundTriggerProfitPercent()) {
                                    BigDecimal percent = new BigDecimal(strategy.getCompoundTradePercent()).divide(new BigDecimal("100"), 4, RoundingMode.DOWN);
                                    BigDecimal compoundAmount = balance.multiply(percent);
                                    
                                    log.info("🔥 触发滚仓模式! 当前收益率: {}% >= {}%, 调整下单金额: {} SOL", 
                                        profitPercent, strategy.getCompoundTriggerProfitPercent(), compoundAmount);
                                        
                                    if (compoundAmount.compareTo(tradeAmount) > 0) {
                                        tradeAmount = compoundAmount;
                                    }
                                }
                            }
                        }
                    } catch (Exception e) {
                        log.warn("计算滚仓条件失败: {}", e.getMessage());
                    }
                }
                // --- 滚仓逻辑 End ---
                
                if (balance.subtract(tradeAmount).compareTo(minBalance) < 0) {
                    log.warn("余额不足跳过: 当前 {}, 需要 {}", balance, tradeAmount);
                    pendingBuys.decrementAndGet();
                    return;
                }
                
                log.info("🤖 [AUTO-BUY-EXEC] 波动性检查通过，执行买入: {}, 金额: {} SOL", tokenMint, tradeAmount);
                
                buyCalled = true;
                buy(tokenMint, tradeAmount).whenComplete((res, ex) -> {
                    pendingBuys.decrementAndGet();
                }).join();
                
            } catch (Exception e) {
                log.error("自动买入异常: {}", tokenMint, e);
                if (!buyCalled) {
                    pendingBuys.decrementAndGet();
                }
            }
        }, sniperExecutor);
    }

    /**
     * 监控持仓盈亏并执行自动止盈/止损
     * 使用 fixedDelay 确保上一次监控任务完全结束后才等待下一次，防止任务堆积
     */
    @Scheduled(fixedDelay = 1000)
    public void monitorPositions() {
        if (positions.isEmpty()) {
            // 即使没持仓，也推送空列表以清空前端
            pushPositionsUpdate(); 
            return;
        }
        
        TradeConfig.StrategyConfig strategy = tradeConfig.getStrategy();
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        
        // 1. 异步触发所有持仓的价格更新和检查
        positions.forEach((mint, position) -> {
            CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {
                try {
                    BigDecimal currentPrice = priceService.getPrice(mint);
                    if (currentPrice == null || currentPrice.compareTo(BigDecimal.ZERO) <= 0) {
                        return;
                    }
                    
                    // 更新持仓数据
                    updatePositionData(position, currentPrice);

                    // 多因子动态止盈逻辑
                    if (tradeConfig.getStrategy().isEnableTrendScore()) {
                        // 0. 优先检测操纵风险 (防御模式)
                        if (trendScoreService.isManipulationSuspected(position)) {
                            // 发现刷量/死板拉升，启用防御模式：
                            // 不看分数，直接使用极窄的追踪止盈 (3%)，确保任何暴跌迹象立即离场
                            // 同时，如果收益已经很高 (>50%)，可以考虑激进卖出，但这里主要靠 trailing stop 保护
                            log.warn("⚠️ ⚠️ ⚠️ 检测到操纵嫌疑 (刷量): {}, 启用防御模式 (3% 追踪止盈)", mint);
                            checkTrailingStop(mint, position, 3.0);
                            
                            // 如果收益已经很高 (>50%)，且回撤稍微大一点点 (2%) 就跑
                            if (position.getProfitLossPercent() != null && position.getProfitLossPercent().doubleValue() > 50) {
                                 checkTrailingStop(mint, position, 2.0);
                            }
                        } else {
                            // 正常 TrendScore 逻辑
                            double score = trendScoreService.calculateScore(position);
                            position.setTrendScore(score); // 更新分数以便前端展示
    
                            // 1. 趋势极强 (>= 70): 不设止盈，让利润奔跑
                            if (score >= 70) {
                                log.debug("🚀 趋势强劲 (Score: {}), 保持持仓: {}", String.format("%.1f", score), mint);
                            } 
                            // 2. 趋势中等 (50-70): 宽幅追踪止盈 (10-15%)
                            else if (score >= 50) {
                                checkTrailingStop(mint, position, 15.0); 
                            }
                            // 3. 趋势偏弱 (30-50): 紧缩追踪止盈 (5-8%)
                            else if (score >= 30) {
                                checkTrailingStop(mint, position, 5.0);
                            }
                            // 4. 趋势崩溃 (< 30): 立即卖出
                            else {
                                log.info("📉 趋势崩溃 (Score: {} < 30), 立即清仓: {}", String.format("%.1f", score), mint);
                                sell(mint, null);
                                return;
                            }
                        }
                        
                        // 多因子模式下，仍然保留“硬性止损”作为最后一道防线
                        if (strategy.isEnabled() && 
                            position.getProfitLossPercent() != null && 
                            position.getProfitLossPercent().doubleValue() <= strategy.getStopLossPercent()) {
                            log.info("🔻 触发硬止损: {}, 收益: {}%", mint, position.getProfitLossPercent());
                            sell(mint, null);
                            return;
                        }
                    } else {
                        // --- 原有的简单止盈止损逻辑 (当多因子关闭时使用) ---
                        
                        // 检查止盈
                        if (strategy.isEnabled() && 
                            position.getProfitLossPercent() != null && 
                            position.getProfitLossPercent().doubleValue() >= strategy.getTakeProfitPercent()) {
                            
                            log.info("💰 触发止盈: {}, 当前收益: {}% >= {}%", 
                                    mint, position.getProfitLossPercent(), strategy.getTakeProfitPercent());
                                    
                            sell(mint, null); // 全部卖出
                        }
                        
                        // 检查止损
                        if (strategy.isEnabled() && 
                            position.getProfitLossPercent() != null && 
                            position.getProfitLossPercent().doubleValue() <= strategy.getStopLossPercent()) {
                            
                            log.info("🔻 触发止损: {}, 当前收益: {}% <= {}%", 
                                    mint, position.getProfitLossPercent(), strategy.getStopLossPercent());
                                    
                            sell(mint, null); // 全部卖出
                            return; // 卖出后不再执行后续检查
                        }
                    }

                    // 检查价格停滞 (长时间无波动)
                    if (strategy.isEnabled() && strategy.getPriceChangeTimeoutSeconds() > 0) {
                        long lastUpdate = position.getLastPriceUpdateTime();
                        // 防止刚启动时立即触发 (init时已设置为now，所以没问题)
                        if (System.currentTimeMillis() - lastUpdate > strategy.getPriceChangeTimeoutSeconds() * 1000) {
                            log.info("⏰ 触发价格停滞卖出: {}, 价格已停滞 {} 秒 (超过 {} 秒)", 
                                    mint, (System.currentTimeMillis() - lastUpdate) / 1000, strategy.getPriceChangeTimeoutSeconds());
                            sell(mint, null);
                        }
                    }
                } catch (Exception e) {
                    log.error("处理持仓更新异常: {}", mint, e);
                }
            }, sniperExecutor);
            futures.add(future);
        });
        
        try {
            // 2. 阻塞等待所有价格更新完成 (Backpressure)
            // 这确保了只有当本轮所有网络请求都回来后，才会开始下一轮的倒计时
            CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
            
            // 3. 触发资产更新
            triggerKlineUpdate();
            
            // 4. 推送实时持仓数据给前端
            pushPositionsUpdate();
            
        } catch (Exception e) {
            log.warn("监控持仓周期执行异常", e);
        }
    }

    /**
     * 推送实时持仓数据
     */
    private void pushPositionsUpdate() {
        try {
            List<Position> positionList = new ArrayList<>(positions.values());
            messagingTemplate.convertAndSend(WebSocketConstants.TOPIC_POSITIONS, positionList);
        } catch (Exception e) {
            log.warn("推送持仓数据失败", e);
        }
    }

    /**
     * 检查追踪止盈
     * @param trailingPercent 回撤百分比阈值 (例如 10.0 表示 10%)
     */
    private void checkTrailingStop(String mint, Position position, double trailingPercent) {
        BigDecimal highest = position.getHighestPrice();
        if (highest == null || highest.compareTo(BigDecimal.ZERO) <= 0) return;
        
        BigDecimal current = position.getCurrentPrice();
        // 回撤比例 = (Highest - Current) / Highest * 100
        BigDecimal pullback = highest.subtract(current)
                .divide(highest, 4, RoundingMode.HALF_UP)
                .multiply(new BigDecimal("100"));
                
        if (pullback.doubleValue() >= trailingPercent) {
            log.info("📉 触发追踪止盈: {}, 最高价: {}, 当前价: {}, 回撤: {}% >= {}%", 
                    mint, highest, current, pullback, trailingPercent);
            sell(mint, null);
        }
    }

    private void updatePositionData(Position position, BigDecimal currentPrice) {
        // 检查价格是否变动
        // 只有当价格变化超过 0.1% 时，才视为有效变动，重置计时器，防止微小噪音导致永远不超时
        BigDecimal lastPrice = position.getLastRecordedPrice();
        if (lastPrice == null) {
            position.setLastRecordedPrice(currentPrice);
            position.setLastPriceUpdateTime(System.currentTimeMillis());
        } else {
            BigDecimal diff = currentPrice.subtract(lastPrice).abs();
            // 阈值: 0.1%
            BigDecimal threshold = lastPrice.multiply(new BigDecimal("0.001"));
            
            // 如果变化 > 0.1%，则更新时间戳
            if (diff.compareTo(threshold) > 0) {
                position.setLastRecordedPrice(currentPrice);
                position.setLastPriceUpdateTime(System.currentTimeMillis());
            }
        }

        position.setCurrentPrice(currentPrice);
        position.setMarketValue(position.getAmount().multiply(currentPrice));
        position.setProfitLoss(position.getMarketValue().subtract(position.getTotalCost()));
        
        // 更新历史最高价 (用于追踪止盈)
        if (position.getHighestPrice() == null || currentPrice.compareTo(position.getHighestPrice()) > 0) {
            position.setHighestPrice(currentPrice);
        }
        
        // 记录价格点 (用于趋势评分)
        // 目前 PriceService 没有返回 Volume，暂时传入 0
        position.getPriceHistory().add(new Position.PricePoint(currentPrice, System.currentTimeMillis(), 0L));
        // 限制历史数据长度，避免内存溢出 (保留最近120个点，即约2分钟)
        if (position.getPriceHistory().size() > 120) {
            position.getPriceHistory().remove(0);
        }
        
        if (position.getTotalCost().compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal pnlPercent = position.getProfitLoss()
                    .divide(position.getTotalCost(), 4, RoundingMode.HALF_UP)
                    .multiply(new BigDecimal("100"));
            position.setProfitLossPercent(pnlPercent);
        }
        position.setUnrealizedPnl(position.getProfitLoss());
    }

    /**
     * 更新持仓的当前价格和盈亏
     */
    private void updatePositionPrice(String tokenMint) {
        Position position = positions.get(tokenMint);
        if (position == null) {
            return;
        }
        
        try {
            // 首先尝试从缓存获取价格
            BigDecimal currentPrice = priceService.getPrice(tokenMint);
            
            // 如果价格无效 (null 或 0)，且 OKX 可能限流，这里可以暂时跳过更新
            // 但因为 PriceService.getPrice 内部有 OKX 调用 (如果缓存未命中)
            // 我们应该在 PriceService 里优化，或者这里接受缓存过期的价格？
            // 目前逻辑是 PriceService.getPrice 会优先查缓存，如果缓存有且未过期直接返回
            // 如果缓存过期，才会去调 API。
            
            // 如果 OKX 限流严重，getPrice 可能会返回 null (fetchPriceFromOkx 返回 null)
            // 这种情况下，保持原有价格不变
            if (currentPrice != null && currentPrice.compareTo(BigDecimal.ZERO) > 0) {
                updatePositionData(position, currentPrice);
            } else {
                // log.debug("跳过价格更新 (获取失败): {}", tokenMint);
            }
        } catch (Exception e) {
            log.warn("更新持仓价格失败: {}", tokenMint, e);
        }
    }
    
    /**
     * 触发K线数据更新（立即推送最新资产快照）
     */
    private void triggerKlineUpdate() {
        try {
            // 异步触发快照记录，立即推送数据
            CompletableFuture.runAsync(() -> {
                try {
                    snapshotService.recordSnapshot();
                    log.debug("交易完成后已触发K线数据更新");
                } catch (Exception e) {
                    log.warn("触发K线数据更新失败: {}", e.getMessage());
                }
            });
        } catch (Exception e) {
            log.warn("触发K线数据更新异常: {}", e.getMessage());
        }
    }
    
    @Data
    @AllArgsConstructor
    private static class PendingOrder {
        String tokenMint;
        long startTime;
        BigDecimal initialPrice;
    }
}

