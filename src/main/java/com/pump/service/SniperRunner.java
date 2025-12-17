package com.pump.service;

import com.pump.config.SniperProperties;
import com.pump.listener.PumpFunSniper;
import com.pump.listener.PumpFunWebSocketListener;
import com.pump.listener.SolanaMintListener;
import com.pump.listener.chain.FilterChain;
import com.pump.trade.MockTradeService;
import com.pump.trade.PriceService;
import com.pump.api.TokenResultListener;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;

@Service
@RequiredArgsConstructor
public class SniperRunner {
    private static final Logger logger = LoggerFactory.getLogger(SniperRunner.class);

    private final SniperProperties properties;
    private final TokenResultListener tokenResultListener;
    private final FilterChain filterChain;
    private final SolanaMintListener solanaMintListener;
    private final TokenService tokenService;
    private final com.pump.service.AllTokenService allTokenService;
    private final MockTradeService mockTradeService;
    private final PriceService priceService;
    private final PumpFunWebSocketListener pumpFunWebSocketListener;

    private PumpFunSniper sniper;

    @PostConstruct
    public void start() {
        logger.info("Initializing Pump.fun sniper engine...");
        sniper = new PumpFunSniper();
        sniper.setSolanaRpcUrl(properties.getRpcUrl()); // 从配置注入 RPC URL
        sniper.setEnableChainListener(properties.isEnableChainListener());
        sniper.setMaxRiskScore(properties.getMaxRiskScore());
        sniper.setEnableAdvancedFilter(properties.isEnableAdvancedFilter());
        sniper.setFilterChain(filterChain); // 注入过滤器责任链
        sniper.setChainListener(solanaMintListener); // 注入链上监听器
        sniper.setTokenService(tokenService); // 注入 TokenService 用于保存通过筛选的代币
        sniper.setAllTokenService(allTokenService); // 注入 AllTokenService 用于保存所有新币
        sniper.setMockTradeService(mockTradeService); // 注入 MockTradeService 用于自动交易
        sniper.setPriceService(priceService); // 注入 PriceService
        sniper.setWsListener(pumpFunWebSocketListener); // 注入 WebSocket Listener
        sniper.registerListener(tokenResultListener);
        sniper.start();
    }

    @PreDestroy
    public void stop() {
        if (sniper != null) {
            logger.info("Stopping Pump.fun sniper engine...");
            sniper.stop();
        }
    }
    
    /**
     * 获取当前过滤状态
     */
    public boolean isFilterEnabled() {
        return sniper != null && sniper.isEnableAdvancedFilter();
    }
    
    /**
     * 设置过滤状态
     */
    public void setFilterEnabled(boolean enabled) {
        if (sniper != null) {
            sniper.setEnableAdvancedFilter(enabled);
            logger.info("过滤状态已{}: {}", enabled ? "启用" : "禁用", enabled);
        } else {
            logger.warn("Sniper 未初始化，无法设置过滤状态");
        }
    }
}

