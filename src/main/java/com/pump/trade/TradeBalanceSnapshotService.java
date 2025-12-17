package com.pump.trade;

import com.pump.entity.AccountBalance;
import com.pump.mapper.AccountBalanceMapper;
import com.pump.trade.config.TradeConfig;
import com.pump.websocket.KlineDataService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 账户余额快照服务（用于生成K线数据）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TradeBalanceSnapshotService {
    
    private final TradeServiceFactory tradeServiceFactory;
    private final AccountBalanceMapper accountBalanceMapper;
    private final TradeConfig tradeConfig;
    private final KlineDataService klineDataService;
    
    private BigDecimal initialBalance; // 初始资金（用于计算盈亏）
    private BigDecimal lastOpen;  // 上一个快照的资产值（用于K线图）
    
    /**
     * 服务启动时立即记录一次初始快照
     */
    @PostConstruct
    public void init() {
        try {
            // 延迟一下，确保其他服务已初始化
            Thread.sleep(2000);
            log.info("初始化余额快照服务，记录初始快照...");
            recordSnapshot();
        } catch (Exception e) {
            log.warn("初始化快照失败，将在定时任务中重试: {}", e.getMessage());
        }
    }
    
    /**
     * 记录余额快照
     */
    @Scheduled(fixedRate = 5000) // 每5秒记录一次（更频繁以实时反映变化）
    public void recordSnapshot() {
        try {
            TradeService tradeService = tradeServiceFactory.getCurrentService();
            
            // 获取当前余额
            BigDecimal balance = tradeService.getBalance().join();
            
            // 获取所有持仓
            List<Position> positions = tradeService.getAllPositions().join();
            
            // 计算持仓市值
            BigDecimal positionValue = positions.stream()
                    .map(Position::getMarketValue)
                    .filter(v -> v != null && v.compareTo(BigDecimal.ZERO) > 0)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            
            // 总资产（账户余额 + 持仓市值）
            BigDecimal totalAssets = balance.add(positionValue);
            
            // 计算盈亏（基于总资产的变化）
            if (initialBalance == null) {
                // 首次初始化，使用总资产作为初始资金基准
                initialBalance = totalAssets;
                log.info("设置初始资金基准: {} SOL (余额: {} SOL + 持仓: {} SOL)", 
                        initialBalance, balance, positionValue);
            }
            
            BigDecimal profitLoss = totalAssets.subtract(initialBalance);
            BigDecimal profitLossPercent = BigDecimal.ZERO;
            if (initialBalance.compareTo(BigDecimal.ZERO) > 0) {
                profitLossPercent = profitLoss
                        .divide(initialBalance, 4, RoundingMode.HALF_UP)
                        .multiply(new BigDecimal("100"));
            }
            
            // 保存快照
            AccountBalance snapshot = new AccountBalance();
            snapshot.setBalance(balance);
            snapshot.setPositionValue(positionValue);
            snapshot.setTotalAssets(totalAssets);
            snapshot.setProfitLoss(profitLoss);
            snapshot.setProfitLossPercent(profitLossPercent);
            snapshot.setSnapshotTime(LocalDateTime.now());
            snapshot.setPlatform(tradeConfig.getCurrentPlatform().getCode());
            
            accountBalanceMapper.insert(snapshot);
            
            // 通过WebSocket推送K线数据（折线图/面积图格式）
            klineDataService.pushKlineDataPoint(totalAssets, snapshot.getSnapshotTime());
            log.debug("推送折线图数据点: time={}, value={}", snapshot.getSnapshotTime(), totalAssets);
            
            // 推送K线图数据（如果有上一个数据点）
            if (lastOpen != null) {
                BigDecimal high = totalAssets.max(lastOpen);
                BigDecimal low = totalAssets.min(lastOpen);
                klineDataService.pushCandlestickDataPoint(
                    lastOpen, high, low, totalAssets, snapshot.getSnapshotTime());
                log.debug("推送K线数据点: OHLC=[{},{},{},{}]", lastOpen, high, low, totalAssets);
            } else {
                log.debug("首次快照，跳过K线图推送");
            }
            lastOpen = totalAssets;
        } catch (Exception e) {
            log.error("记录余额快照失败", e);
        }
    }
    
    // getKlineData 方法已移除，数据通过WebSocket实时推送
    
    /**
     * 重置初始资金（用于测试）
     * 将当前总资产设置为新的初始资金基准
     */
    public void resetInitialBalance() {
        try {
            TradeService tradeService = tradeServiceFactory.getCurrentService();
            BigDecimal balance = tradeService.getBalance().join();
            List<Position> positions = tradeService.getAllPositions().join();
            BigDecimal positionValue = positions.stream()
                    .map(Position::getMarketValue)
                    .filter(v -> v != null && v.compareTo(BigDecimal.ZERO) > 0)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal totalAssets = balance.add(positionValue);
            
            initialBalance = totalAssets;
            log.info("重置初始资金基准: {} SOL (余额: {} SOL + 持仓: {} SOL)", 
                    initialBalance, balance, positionValue);
        } catch (Exception e) {
            log.error("重置初始资金失败", e);
        }
    }
}

