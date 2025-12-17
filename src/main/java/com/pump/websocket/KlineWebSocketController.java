package com.pump.websocket;

import com.pump.entity.AccountBalance;
import com.pump.mapper.AccountBalanceMapper;
import com.pump.websocket.KlineAggregationService.KlinePeriod;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.annotation.SubscribeMapping;
import org.springframework.stereotype.Controller;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * K线WebSocket控制器
 * 处理客户端订阅和历史数据请求
 */
@Slf4j
@Controller
public class KlineWebSocketController {
    
    private final SimpMessagingTemplate messagingTemplate;
    private final AccountBalanceMapper accountBalanceMapper;
    private final KlineAggregationService aggregationService;
    
    public KlineWebSocketController(
            SimpMessagingTemplate messagingTemplate,
            AccountBalanceMapper accountBalanceMapper,
            KlineAggregationService aggregationService) {
        this.messagingTemplate = messagingTemplate;
        this.accountBalanceMapper = accountBalanceMapper;
        this.aggregationService = aggregationService;
    }
    
    /**
     * 客户端订阅时自动推送历史数据
     */
    @SubscribeMapping("/topic/kline/history")
    public Map<String, Object> sendHistoryData() {
        log.info("客户端订阅历史数据，推送所有历史K线数据");
        
        // 查询所有历史数据
        List<AccountBalance> history = accountBalanceMapper.selectList(null);
        
        // 按不同时间周期聚合数据
        Map<String, Object> result = new HashMap<>();
        
        for (KlinePeriod period : KlinePeriod.values()) {
            List<KlineAggregationService.KlineDataPoint> aggregated = 
                aggregationService.aggregate(history, period);
            result.put(period.name().toLowerCase(), aggregated);
        }
        
        log.info("推送历史数据完成，原始数据: {} 条", history.size());
        return result;
    }
    
    /**
     * 客户端请求特定时间周期的历史数据
     */
    @MessageMapping("/kline/history")
    public void getHistoryByPeriod(@Payload Map<String, String> request) {
        try {
            String periodStr = request.get("period");
            KlinePeriod period = KlinePeriod.valueOf(periodStr.toUpperCase());
            
            // 查询所有历史数据
            List<AccountBalance> history = accountBalanceMapper.selectList(null);
            
            // 聚合数据
            List<KlineAggregationService.KlineDataPoint> aggregated = 
                aggregationService.aggregate(history, period);
            
            // 直接发送数组数据，不使用包装对象
            messagingTemplate.convertAndSend("/topic/kline/history/" + period.name().toLowerCase(), aggregated);
            
            log.info("推送 {} 周期历史数据: {} 条", period, aggregated.size());
            
        } catch (Exception e) {
            log.error("获取历史数据失败", e);
        }
    }
}

