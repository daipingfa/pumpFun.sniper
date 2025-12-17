package com.pump.trade;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pump.entity.TestSession;
import com.pump.entity.TradeOrder;
import com.pump.entity.MockPosition;
import com.pump.entity.AccountBalance;
import com.pump.mapper.MockPositionMapper;
import com.pump.mapper.TestSessionMapper;
import com.pump.mapper.TradeOrderMapper;
import com.pump.trade.config.TradeConfig;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@Service
@RequiredArgsConstructor
public class AnalysisService {

    private final TestSessionMapper sessionMapper;
    private final TradeOrderMapper tradeOrderMapper;
    private final MockPositionMapper mockPositionMapper;
    private final com.pump.mapper.AccountBalanceMapper accountBalanceMapper;
    private final TradeConfig tradeConfig;
    private final BalanceService balanceService;
    private final PriceService priceService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    // 当前激活的 Session ID (缓存以减少数据库查询)
    private final AtomicReference<Long> currentSessionId = new AtomicReference<>(null);

    /**
     * 获取当前激活的批次ID
     */
    public Long getCurrentBatchId() {
        if (currentSessionId.get() == null) {
            // 尝试从数据库加载最近一个激活的 session
            LambdaQueryWrapper<TestSession> query = new LambdaQueryWrapper<>();
            query.eq(TestSession::getIsActive, true)
                 .orderByDesc(TestSession::getCreateTime)
                 .last("LIMIT 1");
            TestSession active = sessionMapper.selectOne(query);
            if (active != null) {
                currentSessionId.set(active.getId());
            } else {
                // 如果没有激活的，自动创建一个
                startNewSession("Auto-Init Session");
            }
        }
        return currentSessionId.get();
    }

    /**
     * 计算当前账户总资产 (SOL) = 余额 + 持仓市值
     */
    private BigDecimal calculateCurrentTotalAssets() {
        BigDecimal balance = BigDecimal.ZERO;
        try {
            balance = balanceService.getBalance().join();
        } catch (Exception e) {
            log.error("获取余额失败", e);
        }

        BigDecimal positionsValue = BigDecimal.ZERO;
        try {
            List<MockPosition> positions = mockPositionMapper.selectList(null);
            for (MockPosition pos : positions) {
                BigDecimal price = priceService.getPrice(pos.getTokenMint());
                if (price != null) {
                    positionsValue = positionsValue.add(pos.getAmount().multiply(price));
                }
            }
        } catch (Exception e) {
            log.error("计算持仓市值失败", e);
        }

        return balance.add(positionsValue);
    }

    /**
     * 开启新的测试批次
     */
    @Transactional
    public TestSession startNewSession(String name) {
        BigDecimal currentAssets = calculateCurrentTotalAssets();

        // 1. 结束旧的 session
        Long oldId = currentSessionId.get();
        if (oldId != null) {
            TestSession oldSession = sessionMapper.selectById(oldId);
            if (oldSession != null) {
                oldSession.setIsActive(false);
                oldSession.setEndTime(LocalDateTime.now());
                oldSession.setFinalTotalAssets(currentAssets); // 记录结束时资产
                sessionMapper.updateById(oldSession);
            }
        }

        // 2. 创建新的 session
        TestSession newSession = new TestSession();
        if (name == null || name.isEmpty()) {
            name = "Batch-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        }
        newSession.setName(name);
        newSession.setCreateTime(LocalDateTime.now());
        newSession.setIsActive(true);
        newSession.setInitialTotalAssets(currentAssets); // 记录开始时资产
        
        // 保存当前策略快照
        try {
            String configJson = objectMapper.writeValueAsString(tradeConfig.getStrategy());
            newSession.setStrategyConfigJson(configJson);
        } catch (Exception e) {
            log.error("序列化策略配置失败", e);
            newSession.setStrategyConfigJson("{}");
        }

        sessionMapper.insert(newSession);
        currentSessionId.set(newSession.getId());
        
        log.info("已开启新的测试批次: {} (ID: {}), 初始资产: {} SOL", 
                newSession.getName(), newSession.getId(), currentAssets);
        return newSession;
    }

    /**
     * 获取所有批次列表
     */
    public List<TestSession> getAllSessions() {
        return sessionMapper.selectList(new LambdaQueryWrapper<TestSession>()
                .orderByDesc(TestSession::getCreateTime));
    }

    /**
     * 获取指定批次的统计分析
     */
    public BatchAnalysisResult analyzeBatch(Long batchId) {
        TestSession session = sessionMapper.selectById(batchId);
        if (session == null) return null;

        List<TradeOrder> orders = tradeOrderMapper.selectList(new LambdaQueryWrapper<TradeOrder>()
                .eq(TradeOrder::getBatchId, batchId)
                .orderByAsc(TradeOrder::getCreateTime));

        BatchAnalysisResult result = new BatchAnalysisResult();
        result.setBatchId(batchId);
        result.setBatchName(session.getName());
        result.setStrategyConfig(session.getStrategyConfigJson());
        result.setStartTime(session.getCreateTime());
        
        // Initialize with zeros
        result.setTotalPnL(BigDecimal.ZERO);
        result.setTotalFee(BigDecimal.ZERO);
        result.setMaxProfit(BigDecimal.ZERO);
        result.setMaxLoss(BigDecimal.ZERO);
        result.setTradeHistory(new ArrayList<>());
        
        if (orders.isEmpty()) {
            return result;
        }

        int totalTrades = 0; // 定义为一次买入算一次交易，或者买入卖出成对算？这里简单点，订单总数
        int buyCount = 0;
        int sellCount = 0;
        int winCount = 0;
        int lossCount = 0;
        
        BigDecimal totalPnL = BigDecimal.ZERO;
        BigDecimal totalFee = BigDecimal.ZERO;
        BigDecimal maxProfit = BigDecimal.ZERO;
        BigDecimal maxLoss = BigDecimal.ZERO;

        // 计算净值法盈亏 (优先使用净值法)
        BigDecimal netValuePnL = null;
        if (session.getInitialTotalAssets() != null) {
            BigDecimal finalAssets;
            if (Boolean.TRUE.equals(session.getIsActive())) {
                finalAssets = calculateCurrentTotalAssets();
            } else {
                finalAssets = session.getFinalTotalAssets();
            }
            
            if (finalAssets != null) {
                netValuePnL = finalAssets.subtract(session.getInitialTotalAssets());
            }
        }

        // 计算持仓时长
        long totalHoldingSeconds = 0;
        long maxHoldingSeconds = 0;
        long minHoldingSeconds = Long.MAX_VALUE;
        int holdingCount = 0; // 只统计完成了闭环交易的

        Map<String, LocalDateTime> buyTimeMap = new HashMap<>();

        // 简单的资金曲线模拟 (基于累积盈亏)
        // 注意：这里只统计已实现的盈亏 (SELL单)
        for (TradeOrder order : orders) {
            totalTrades++;
            if ("BUY".equalsIgnoreCase(order.getTradeType())) {
                buyCount++;
                // 记录买入时间，简单的先进先出或覆盖，假设同一时刻同一币种只有一笔持仓
                buyTimeMap.put(order.getTokenMint(), order.getCreateTime());
            } else if ("SELL".equalsIgnoreCase(order.getTradeType())) {
                sellCount++;
                
                // 计算持仓时长
                LocalDateTime buyTime = buyTimeMap.get(order.getTokenMint());
                long holdingSeconds = 0;
                if (buyTime != null) {
                    holdingSeconds = Duration.between(buyTime, order.getCreateTime()).getSeconds();
                    totalHoldingSeconds += holdingSeconds;
                    maxHoldingSeconds = Math.max(maxHoldingSeconds, holdingSeconds);
                    minHoldingSeconds = Math.min(minHoldingSeconds, holdingSeconds);
                    holdingCount++;
                    // 移除以防止干扰下一次（虽然 Sniper 模式通常不复购同一个，但以防万一）
                    buyTimeMap.remove(order.getTokenMint());
                }

                BigDecimal profit = order.getProfit();
                if (profit != null) {
                    totalPnL = totalPnL.add(profit);
                    
                    if (profit.compareTo(BigDecimal.ZERO) > 0) {
                        winCount++;
                        if (profit.compareTo(maxProfit) > 0) maxProfit = profit;
                    } else {
                        lossCount++;
                        if (profit.compareTo(maxLoss) < 0) maxLoss = profit;
                    }
                }
            }
            
            if (order.getFee() != null) {
                totalFee = totalFee.add(order.getFee());
            }
        }
        
        // 计算平均持仓时长
        if (holdingCount > 0) {
            result.setAvgHoldingSeconds(totalHoldingSeconds / holdingCount);
            result.setMaxHoldingSeconds(maxHoldingSeconds);
            result.setMinHoldingSeconds(minHoldingSeconds);
        } else {
            result.setAvgHoldingSeconds(0L);
            result.setMaxHoldingSeconds(0L);
            result.setMinHoldingSeconds(0L);
        }

        result.setTotalOrders(totalTrades);
        result.setBuyCount(buyCount);
        result.setSellCount(sellCount);
        
        // 如果能算净值法盈亏，覆盖 TotalPnL
        if (netValuePnL != null) {
            result.setTotalPnL(netValuePnL);
        } else {
            result.setTotalPnL(totalPnL);
        }
        
        result.setTotalFee(totalFee);
        result.setMaxProfit(maxProfit);
        result.setMaxLoss(maxLoss);
        
        if (sellCount > 0) {
            double winRate = (double) winCount / sellCount * 100.0;
            result.setWinRate(winRate);
        }

        // 填充精简历史用于绘图
        List<TradeOrderSummary> summaryList = new ArrayList<>();
        // 重新遍历一遍或复用之前的逻辑来填充 holdingTime 到 details，这里简单处理，TradeOrderSummary 暂时只加 holdingSeconds
        // 由于 orders 是顺序的，我们再跑一遍或者在上面一起做。上面为了计算 avg 已经跑了一遍。
        // 为了简单，我们在 TradeOrderSummary 里也加上 holdingTime，方便前端每一单都显示
        
        // Reset map for second pass
        buyTimeMap.clear();
        
        for (TradeOrder order : orders) {
            Long duration = null;
            if ("BUY".equalsIgnoreCase(order.getTradeType())) {
                buyTimeMap.put(order.getTokenMint(), order.getCreateTime());
            } else if ("SELL".equalsIgnoreCase(order.getTradeType())) {
                LocalDateTime buyTime = buyTimeMap.get(order.getTokenMint());
                if (buyTime != null) {
                    duration = Duration.between(buyTime, order.getCreateTime()).getSeconds();
                    buyTimeMap.remove(order.getTokenMint());
                }
            }
            
            summaryList.add(TradeOrderSummary.builder()
                    .tokenMint(order.getTokenMint())
                    .tradeType(order.getTradeType())
                    .profit(order.getProfit())
                    .timestamp(order.getCreateTime())
                    .holdingSeconds(duration) // Only SELL orders will have this populated
                    .build());
        }
        result.setTradeHistory(summaryList);
        
        // 填充资产快照历史
        result.setInitialTotalAssets(session.getInitialTotalAssets());
        List<AccountBalance> balances = accountBalanceMapper.selectList(new LambdaQueryWrapper<AccountBalance>()
                .ge(AccountBalance::getSnapshotTime, session.getCreateTime())
                .le(session.getEndTime() != null, AccountBalance::getSnapshotTime, session.getEndTime())
                .orderByAsc(AccountBalance::getSnapshotTime));

        List<AssetSnapshot> assetHistory = new ArrayList<>();
        for (AccountBalance b : balances) {
             assetHistory.add(AssetSnapshot.builder()
                 .timestamp(b.getSnapshotTime())
                 .totalAssets(b.getTotalAssets())
                 .build());
        }
        result.setAssetSnapshotHistory(assetHistory);

        return result;
    }

    @Data
    public static class BatchAnalysisResult {
        private Long batchId;
        private String batchName;
        private LocalDateTime startTime;
        private String strategyConfig; // JSON
        
        private int totalOrders;
        private int buyCount;
        private int sellCount;
        
        private BigDecimal totalPnL;
        private BigDecimal totalFee;
        private double winRate; // %
        
        private BigDecimal maxProfit;
        private BigDecimal maxLoss;
        
        private Long avgHoldingSeconds;
        private Long maxHoldingSeconds;
        private Long minHoldingSeconds;
        
        private BigDecimal initialTotalAssets;

        private List<TradeOrderSummary> tradeHistory; // 用于绘图
        private List<AssetSnapshot> assetSnapshotHistory; // 用于绘制净值曲线
    }

    @Data
    @Builder
    public static class AssetSnapshot {
        private LocalDateTime timestamp;
        private BigDecimal totalAssets;
    }

    @Data
    @Builder
    public static class TradeOrderSummary {
        private String tokenMint;
        private String tradeType; // BUY/SELL
        private BigDecimal profit;
        private LocalDateTime timestamp;
        private Long holdingSeconds;
    }
}

