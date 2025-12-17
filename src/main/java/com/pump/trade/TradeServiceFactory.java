package com.pump.trade;

import com.pump.trade.config.TradeConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 交易服务工厂
 * 根据配置切换不同的交易平台
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TradeServiceFactory {
    
    private final TradeConfig tradeConfig;
    private final MockTradeService mockTradeService;
    // TODO: 后续添加 OKXTradeService, BinanceTradeService
    
    // 交易服务缓存
    private final Map<TradePlatform, TradeService> serviceCache = new ConcurrentHashMap<>();
    
    private TradeService currentService;
    
    @PostConstruct
    public void init() {
        // 注册服务
        serviceCache.put(TradePlatform.MOCK, mockTradeService);
        // TODO: serviceCache.put(TradePlatform.OKX, okxTradeService);
        // TODO: serviceCache.put(TradePlatform.BINANCE, binanceTradeService);
        
        // 初始化当前服务
        switchTo(tradeConfig.getCurrentPlatform());
    }
    
    /**
     * 获取当前交易服务
     */
    public TradeService getCurrentService() {
        return currentService != null ? currentService : mockTradeService;
    }
    
    /**
     * 切换到指定的交易平台
     */
    public boolean switchTo(TradePlatform platform) {
        TradeService service = serviceCache.get(platform);
        if (service == null) {
            log.error("交易平台 {} 未实现或未注册", platform);
            return false;
        }
        
        if (!service.isAvailable()) {
            log.error("交易平台 {} 当前不可用", platform);
            return false;
        }
        
        currentService = service;
        tradeConfig.setCurrentPlatform(platform);
        log.info("✅ 已切换到交易平台: {}", platform.getDisplayName());
        return true;
    }
    
    /**
     * 获取指定平台的交易服务
     */
    public TradeService getService(TradePlatform platform) {
        return serviceCache.get(platform);
    }
    
    /**
     * 获取当前平台
     */
    public TradePlatform getCurrentPlatform() {
        return tradeConfig.getCurrentPlatform();
    }
}

