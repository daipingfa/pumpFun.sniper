package com.pump.websocket;

import com.pump.entity.AccountBalance;
import com.pump.mapper.AccountBalanceMapper;
import com.pump.websocket.KlineAggregationService.KlinePeriod;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * K线数据推送服务
 */
@Slf4j
@Service
public class KlineDataService {
    
    private final SimpMessagingTemplate messagingTemplate;
    private final AccountBalanceMapper accountBalanceMapper;
    private final KlineAggregationService aggregationService;
    
    public KlineDataService(
            SimpMessagingTemplate messagingTemplate,
            AccountBalanceMapper accountBalanceMapper,
            KlineAggregationService aggregationService) {
        this.messagingTemplate = messagingTemplate;
        this.accountBalanceMapper = accountBalanceMapper;
        this.aggregationService = aggregationService;
    }
    
    /**
     * 推送所有时间周期的历史数据（连接时调用）
     */
    public void pushAllHistoryData() {
        try {
            // 查询所有历史数据
            List<AccountBalance> history = accountBalanceMapper.selectList(null);
            
            // 按不同时间周期推送
            for (KlinePeriod period : KlinePeriod.values()) {
                List<KlineAggregationService.KlineDataPoint> aggregated = 
                    aggregationService.aggregate(history, period);
                
                // 发送历史数据
                messagingTemplate.convertAndSend("/topic/kline/history/" + period.name().toLowerCase(), 
                    aggregated);
            }
        } catch (Exception e) {
            log.error("推送历史数据失败", e);
        }
    }
    
    /**
     * 推送K线数据点（折线图/面积图格式）
     * 格式: { time: number, value: number }
     */
    public void pushKlineDataPoint(BigDecimal totalAssets, LocalDateTime snapshotTime) {
        try {
            // 转换为Unix时间戳（秒）
            long timestamp = snapshotTime.atZone(ZoneId.systemDefault()).toEpochSecond();
            
            // 创建数据点，格式与前端测试组件一致
            KlineDataPoint dataPoint = new KlineDataPoint();
            dataPoint.time = timestamp;
            dataPoint.value = totalAssets.doubleValue();
            
            // 发送到WebSocket客户端
            messagingTemplate.convertAndSend("/topic/kline", dataPoint);
            log.debug("推送K线数据点: time={}, value={}", timestamp, totalAssets);
            
        } catch (Exception e) {
            log.error("推送K线数据点失败", e);
        }
    }
    
    /**
     * 推送K线数据点（K线图格式）
     * 格式: { time: number, open: number, high: number, low: number, close: number }
     */
    public void pushCandlestickDataPoint(
            BigDecimal open, BigDecimal high, BigDecimal low, BigDecimal close, 
            LocalDateTime snapshotTime) {
        try {
            // 转换为Unix时间戳（秒）
            long timestamp = snapshotTime.atZone(ZoneId.systemDefault()).toEpochSecond();
            
            // 创建K线数据点
            CandlestickDataPoint dataPoint = new CandlestickDataPoint();
            dataPoint.time = timestamp;
            dataPoint.open = open.doubleValue();
            dataPoint.high = high.doubleValue();
            dataPoint.low = low.doubleValue();
            dataPoint.close = close.doubleValue();
            
            // 发送到WebSocket客户端
            messagingTemplate.convertAndSend("/topic/kline/candlestick", dataPoint);
            log.debug("推送K线数据点: time={}, OHLC=[{},{},{},{}]", 
                    timestamp, open, high, low, close);
            
        } catch (Exception e) {
            log.error("推送K线数据点失败", e);
        }
    }
    
    /**
     * K线数据点（折线图/面积图）
     */
    public static class KlineDataPoint {
        public long time;  // Unix时间戳（秒）
        public double value;  // 账户总资产值
    }
    
    /**
     * K线数据点（蜡烛图）
     */
    public static class CandlestickDataPoint {
        public long time;  // Unix时间戳（秒）
        public double open;
        public double high;
        public double low;
        public double close;
    }
}

