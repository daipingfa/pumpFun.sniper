package com.pump.listener;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.pump.listener.model.TokenEvent;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.springframework.stereotype.Component;


import java.net.URI;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * pump.fun WebSocket 监听客户端
 * 实时监听新币创建事件
 */
@Slf4j
@Component
@Setter
@Getter
public class PumpFunWebSocketListener {
    
    private static final String PUMP_FUN_WS_URL = "wss://pumpportal.fun/api/data";
    
    private WebSocketClient client;
    private Consumer<TokenEvent> onNewToken;
    private Gson gson;
    private boolean isConnected = false;
    private final Set<String> subscribedMints = ConcurrentHashMap.newKeySet(); // 记录已订阅的 Mint，用于重连时恢复

    /**
     * -- GETTER --
     *  获取消息统计
     */
    @Getter
    private long messageCount = 0; // 消息计数器
    /**
     * -- GETTER --
     *  获取最后消息时间
     */
    @Getter
    private long lastMessageTime = 0; // 最后消息时间
    @Setter
    private boolean verboseMode = true; // 详细输出模式
    
    // 用于异步重连的线程池
    private final ExecutorService reconnectExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "websocket-reconnect");
        t.setDaemon(true);
        return t;
    });
    
    // 用于心跳的调度器
    private final ScheduledExecutorService heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "websocket-heartbeat");
        t.setDaemon(true);
        return t;
    });
    
    private volatile boolean isReconnecting = false; // 防止重复重连
    private volatile boolean isShutdown = false; // 标记是否正在关闭
    private ScheduledFuture<?> heartbeatTask; // 心跳任务
    private ScheduledFuture<?> connectionCheckTask; // 连接检查任务
    private long lastPongTime = 0; // 最后收到 pong/消息 的时间
    private static final long HEARTBEAT_INTERVAL = 30000; // 心跳检测间隔：30秒
    private static final long CONNECTION_CHECK_INTERVAL = 10; // 连接检查间隔：10秒
    private static final long CONNECTION_TIMEOUT = 90000; // 连接超时：90秒（未收到消息/pong）
    
    @Setter
    private Consumer<TokenEvent> onTradeEvent; // 交易事件回调

    // onNewToken is already defined above, removing duplicate
    // private Consumer<TokenEvent> onNewToken; // 新币事件回调

    public PumpFunWebSocketListener() {
        this.gson = new Gson();
    }

    public PumpFunWebSocketListener(Consumer<TokenEvent> onNewToken) {
        this(onNewToken, null);
    }
    
    public PumpFunWebSocketListener(Consumer<TokenEvent> onNewToken, Consumer<TokenEvent> onTradeEvent) {
        this.onNewToken = onNewToken;
        this.onTradeEvent = onTradeEvent;
        this.gson = new Gson();
    }

    /**
     * 连接到 pump.fun WebSocket
     */
    public void connect() {
        try {
            URI serverUri = new URI(PUMP_FUN_WS_URL);
            
            client = new WebSocketClient(serverUri) {
                @Override
                public void onOpen(ServerHandshake handshake) {
                    isConnected = true;
                    messageCount = 0;
                    lastMessageTime = System.currentTimeMillis();
                    lastPongTime = System.currentTimeMillis();
                    log.info("✅ Pump.fun WebSocket 连接成功！");
                    
                    // 🔥 关键：连接成功后必须立即发送订阅消息
                    sendSubscribeMessage();
                    
                    // 重发之前的交易订阅
                    if (!subscribedMints.isEmpty()) {
                        log.info("🔄 连接恢复，重新订阅 {} 个代币交易...", subscribedMints.size());
                        subscribeToTokenTrade(new java.util.ArrayList<>(subscribedMints));
                    }
                    
                    // 启动心跳机制
                    startHeartbeat();
                    
                    // 启动连接丢失检测
                    startConnectionLostDetection();
                }
                
                @Override
                public void onMessage(String message) {
                    try {
                        messageCount++;
                        lastMessageTime = System.currentTimeMillis();
                        lastPongTime = System.currentTimeMillis(); // 收到任何消息都更新心跳时间
                        
                        // 实时输出：显示收到消息（每10条消息输出一次统计，或每条都输出）
                        if (verboseMode) {
                            if (messageCount % 10 == 0) {
                                log.info("📨 已接收 {} 条消息 (最后一条: {} 字符)", 
                                    messageCount, message.length());
                            } else {
                                log.debug("📨 收到消息 #{} ({} 字符)", messageCount, message.length());
                            }
                        }
                        
                        handleMessage(message);
                    } catch (Exception e) {
                        log.error("处理消息时出错: " + message, e);
                    }
                }
                
                @Override
                public void onClose(int code, String reason, boolean remote) {
                    isConnected = false;
                    log.warn("WebSocket 连接关闭: code={}, reason={}, remote={}", code, reason, remote);
                    
                    // 停止心跳
                    stopHeartbeat();
                    
                    // 自动重连（在独立线程中执行，避免在 WebSocket 线程中直接调用）
                    // 对于所有异常关闭（包括 code=1006），都应该尝试重连
                    if (!isReconnecting) {
                        log.info("准备重新连接... (code={}, reason={}, remote={})", code, reason, remote);
                        scheduleReconnect();
                    }
                }
                
                @Override
                public void onError(Exception ex) {
                    log.error("WebSocket 错误", ex);
                }
                
            };
            
            // 配置连接丢失检测参数（单位：秒）
            // 如果在这个时间内没有收到任何数据，库会认为连接丢失并自动关闭
            client.setConnectionLostTimeout(120); // 120秒连接丢失超时（增加超时时间）
            
            client.connect();
        } catch (Exception e) {
            log.error("连接 WebSocket 失败", e);
        }
    }
    
    /**
     * 处理接收到的消息
     */
    private void handleMessage(String message) {
        try {
            // 实时输出原始消息（截取前200字符避免过长）
            if (verboseMode) {
                String preview = message.length() > 200 ? message.substring(0, 200) + "..." : message;
                log.info("📥 原始消息: {}", preview);
            }
            
            JsonObject json = JsonParser.parseString(message).getAsJsonObject();
            String type = json.has("type") ? json.get("type").getAsString() : "";
            String txType = json.has("txType") ? json.get("txType").getAsString() : "";
            
            // 输出消息类型
            if (verboseMode && (!type.isEmpty() || !txType.isEmpty())) {
                log.info("📋 消息类型: type={}, txType={}", type, txType);
            }
            
            // 处理新币事件 - 支持多种格式：
            // 1. type="newToken" 或 "new_token"
            // 2. txType="create" (pump.fun 实际格式)
            // 3. 包含 mint 和 name 字段的 JSON
            boolean isNewToken = "newToken".equals(type) || "new_token".equals(type) || 
                                 "create".equals(txType) ||
                                 message.contains("newToken") || message.contains("new_token") || 
                                 (json.has("mint") && json.has("name") && !json.has("txType")); // 加一个 !has(txType) 防止误判交易
            
            boolean isTrade = "trade".equals(type) || "buy".equals(txType) || "sell".equals(txType);

            if (isNewToken) {
                TokenEvent event = gson.fromJson(json, TokenEvent.class);
                
                // 如果 type 字段为空，尝试从 txType 设置
                if (event.getType() == null || event.getType().isEmpty()) {
                    if (!txType.isEmpty()) {
                        event.setType(txType);
                    } else if (json.has("type")) {
                        event.setType(json.get("type").getAsString());
                    } else {
                        event.setType("create"); // 默认值
                    }
                }
                
                // 如果 creator 为空，尝试使用 traderPublicKey
                if ((event.getCreator() == null || event.getCreator().isEmpty()) && 
                    event.getTraderPublicKey() != null && !event.getTraderPublicKey().isEmpty()) {
                    event.setCreator(event.getTraderPublicKey());
                }
                
                // 设置时间戳（如果没有）
                if (event.getTimestamp() == null) {
                    event.setTimestamp(System.currentTimeMillis());
                }
                
                if (event.getMint() != null && !event.getMint().isEmpty()) {
                    log.info("\n" + "🚀".repeat(30));
                    log.info("🚀🚀🚀 监听到新币！🚀🚀🚀");
                    log.info("🚀 Mint: {}", event.getMint());
                    log.info("🚀 名称: {}", event.getName());
                    log.info("🚀 符号: {}", event.getSymbol());
                    log.info("🚀 创建者: {}", event.getCreator() != null ? event.getCreator() : event.getTraderPublicKey());
                    log.info("🚀 SOL 数量: {}", event.getSolAmount());
                    log.info("🚀 市值: {} SOL", event.getMarketCapSol());
                    log.info("🚀 新币详情: {}", event);
                    log.info("🚀".repeat(30) + "\n");
                    
                    if (onNewToken != null) {
                        onNewToken.accept(event);
                    }
                } else {
                    log.warn("⚠️  新币事件但 mint 为空: {}", message);
                }
            } else if (isTrade) {
                // 处理交易事件
                TokenEvent event = gson.fromJson(json, TokenEvent.class);
                if (event.getMint() != null) {
                    if (verboseMode) {
                        log.debug("📊 交易事件: {} {} {} SOL", event.getTxType(), event.getMint(), event.getSolAmount());
                    }
                    if (onTradeEvent != null) {
                        onTradeEvent.accept(event);
                    }
                }
            } else {
                // 输出其他类型的事件信息
                if (verboseMode) {
                    log.info("ℹ️  收到其他类型消息 (type={}): {}", type, 
                        message.length() > 100 ? message.substring(0, 100) + "..." : message);
                } else {
                    log.debug("收到其他类型事件: {}", message);
                }
            }
        } catch (Exception e) {
            log.error("解析消息失败: " + message, e);
            if (verboseMode) {
                log.info("⚠️  无法解析为 JSON，可能是心跳或其他格式: {}", 
                    message.length() > 100 ? message.substring(0, 100) : message);
            }
        }
    }
    
    /**
     * 发送订阅消息
     */
    private void sendSubscribeMessage() {
        if (client != null && isConnected && client.isOpen()) {
            try {
                // 默认订阅新币
                String subscribeMessage = "{\"method\":\"subscribeNewToken\"}";
                client.send(subscribeMessage);
                log.info("📤 已发送新币订阅消息: {}", subscribeMessage);
                
                // 如果有 pending 的交易订阅，可以在这里重发（需要维护一个订阅列表）
                // 暂时略过
            } catch (Exception e) {
                log.error("❌ 发送订阅消息失败", e);
            }
        }
    }
    
    /**
     * 订阅指定代币的交易信息
     * @param mints 代币 Mint 地址列表
     */
    public void subscribeToTokenTrade(List<String> mints) {
        if (mints == null || mints.isEmpty()) return;
        
        // 记录到订阅集合
        subscribedMints.addAll(mints);
        
        if (client != null && isConnected && client.isOpen()) {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("method", "subscribeTokenTrade");
                com.google.gson.JsonArray keys = new com.google.gson.JsonArray();
                for (String mint : mints) {
                    keys.add(mint);
                }
                payload.add("keys", keys);
                
                String msg = gson.toJson(payload);
                client.send(msg);
                log.info("📤 已发送交易订阅消息: 包含 {} 个代币", mints.size());
            } catch (Exception e) {
                log.error("❌ 发送交易订阅消息失败", e);
            }
        } else {
            log.warn("⚠️ 无法订阅交易: 连接未就绪，已加入待订阅列表 (当前列表大小: {})", subscribedMints.size());
        }
    }

    /**
     * 取消订阅指定代币的交易信息
     * @param mint 代币 Mint 地址
     */
    public void unsubscribeTokenTrade(String mint) {
        if (mint == null || mint.isEmpty()) return;
        
        // 从订阅集合中移除
        subscribedMints.remove(mint);
        
        // 目前 pump.fun API 似乎没有公开 unsubscribeTokenTrade 方法
        // 但我们可以从本地集合移除，防止重连时再次订阅
        // 如果 API 支持，可以添加发送 unsubscribe 消息的逻辑
        log.info("🔕 已移除代币订阅记录: {}", mint);
    }
    
    /**
     * 计划重连（在独立线程中执行）
     */
    private void scheduleReconnect() {
        if (isReconnecting || isShutdown) {
            log.debug("重连跳过: isReconnecting={}, isShutdown={}", isReconnecting, isShutdown);
            return;
        }
        
        if (reconnectExecutor.isShutdown()) {
            log.info("系统正在关闭 (Executor Shutdown)，停止重连任务");
            return;
        }
        
        isReconnecting = true;
        try {
            reconnectExecutor.submit(() -> {
                try {
                    if (isShutdown) return;
                    log.info("等待 3 秒后重新连接...");
                    Thread.sleep(3000);
                    
                    if (isShutdown) return;
                    // 在独立线程中执行重连
                    log.info("开始重新连接...");
                    connect();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    log.warn("重连等待被中断");
                } catch (Exception e) {
                    log.error("重连失败", e);
                } finally {
                    // 延迟重置标志，给连接一些时间建立
                    try {
                        Thread.sleep(2000);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    isReconnecting = false;
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {
             log.warn("重连任务被拒绝 (执行器已关闭): {}", e.getMessage());
             isReconnecting = false;
        } catch (Exception e) {
            log.warn("提交重连任务失败 (可能是系统正在关闭): {}", e.getMessage());
            isReconnecting = false;
        }
    }
    
    /**
     * 启动心跳机制：定期发送 ping 保持连接活跃
     */
    private void startHeartbeat() {
        stopHeartbeat(); // 先停止已有的心跳任务
        
        heartbeatTask = heartbeatExecutor.scheduleAtFixedRate(() -> {
            if (client != null && isConnected && client.isOpen()) {
                try {
                    // Java-WebSocket 库自动处理 ping/pong，我们只需要通过发送消息来保持连接活跃
                    // 如果长时间没有数据交互，可以通过发送一个轻量级的消息来保持连接
                    // 但 pump.fun 的 WebSocket 可能会定期发送数据，所以我们主要监控连接状态
                    lastPongTime = System.currentTimeMillis(); // 更新心跳时间
                    log.debug("💓 心跳检测 - 连接状态正常");
                } catch (Exception e) {
                    log.error("心跳检测失败", e);
                    // 如果心跳检测失败，可能是连接已断开，尝试重连
                    if (!isReconnecting) {
                        scheduleReconnect();
                    }
                }
            }
        }, HEARTBEAT_INTERVAL, HEARTBEAT_INTERVAL, TimeUnit.MILLISECONDS);
    }
    
    /**
     * 停止心跳机制
     */
    private void stopHeartbeat() {
        if (heartbeatTask != null && !heartbeatTask.isCancelled()) {
            heartbeatTask.cancel(false);
            heartbeatTask = null;
        }
        if (connectionCheckTask != null && !connectionCheckTask.isCancelled()) {
            connectionCheckTask.cancel(false);
            connectionCheckTask = null;
        }
    }
    
    /**
     * 启动连接丢失检测：定期检查连接状态
     */
    private void startConnectionLostDetection() {
        connectionCheckTask = heartbeatExecutor.scheduleAtFixedRate(() -> {
            if (!isConnected || client == null) {
                return;
            }
            
            boolean isOpen = client.isOpen();
            long timeSinceLastMessage = System.currentTimeMillis() - lastMessageTime;
            long timeSinceLastActivity = System.currentTimeMillis() - lastPongTime;
            
            // 检查连接是否真的断开
            if (!isOpen) {
                log.warn("⚠️  连接已关闭，准备重连...");
                if (!isReconnecting) {
                    scheduleReconnect();
                }
                return;
            }
            
            // 如果长时间未收到任何消息或活动，可能连接已失效
            if (timeSinceLastActivity > CONNECTION_TIMEOUT) {
                log.warn("⚠️  连接可能已失效：{} 秒未收到任何消息/活动", timeSinceLastActivity / 1000);
                // 尝试关闭并重连
                if (!isReconnecting) {
                    log.info("主动关闭失效连接并重连...");
                    try {
                        client.close();
                    } catch (Exception e) {
                        log.error("关闭连接失败", e);
                    }
                    scheduleReconnect();
                }
            } else if (timeSinceLastMessage > CONNECTION_TIMEOUT / 2) {
                // 如果超过一半超时时间未收到消息，记录警告
                log.debug("连接状态检查：{} 秒未收到消息", timeSinceLastMessage / 1000);
            }
        }, CONNECTION_CHECK_INTERVAL, CONNECTION_CHECK_INTERVAL, TimeUnit.SECONDS);
    }
    
    /**
     * 关闭资源
     */
    public void shutdown() {
        isShutdown = true; // 标记正在关闭
        isReconnecting = false; // 停止重连
        stopHeartbeat(); // 停止心跳
        
        if (heartbeatExecutor != null && !heartbeatExecutor.isShutdown()) {
            heartbeatExecutor.shutdown();
            try {
                if (!heartbeatExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                    heartbeatExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                heartbeatExecutor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        
        if (reconnectExecutor != null && !reconnectExecutor.isShutdown()) {
            reconnectExecutor.shutdown();
            try {
                if (!reconnectExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                    reconnectExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                reconnectExecutor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
        disconnect();
    }
    
    /**
     * 断开连接
     */
    public void disconnect() {
        if (client != null && isConnected) {
            client.close();
            isConnected = false;
            log.info("WebSocket 已断开");
        }
    }
    
    /**
     * 检查连接状态
     */
    public boolean isConnected() {
        return isConnected && client != null && client.isOpen();
    }

    /**
     * 检查是否长时间未收到消息
     */
    public boolean isAlive() {
        if (lastMessageTime == 0) {
            return false;
        }
        long timeSinceLastMessage = System.currentTimeMillis() - lastMessageTime;
        return timeSinceLastMessage < 60000; // 60秒内收到过消息认为存活
    }
}


