package com.pump.websocket;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;

/**
 * WebSocket订阅事件监听器
 * 当客户端订阅时，自动推送历史数据
 */
@Slf4j
@Component
public class KlineWebSocketEventListener implements ApplicationListener<SessionSubscribeEvent> {
    
    @Autowired
    private KlineDataService klineDataService;
    
    @Override
    public void onApplicationEvent(SessionSubscribeEvent event) {
        StompHeaderAccessor headerAccessor = StompHeaderAccessor.wrap(event.getMessage());
        String destination = headerAccessor.getDestination();
        
        log.info("客户端订阅: {}", destination);
        
        // 如果订阅了历史数据，推送所有历史数据
        if (destination != null && destination.startsWith("/topic/kline")) {
            // 延迟一下，确保订阅已建立
            new Thread(() -> {
                try {
                    Thread.sleep(500);
                    klineDataService.pushAllHistoryData();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }).start();
        }
    }
}

