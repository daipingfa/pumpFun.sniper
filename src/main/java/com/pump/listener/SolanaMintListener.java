package com.pump.listener;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Solana 链上 Mint 监听器
 * 通过 RPC 轮询监听 pump.fun 程序创建的新 Mint
 */
@Component
public class SolanaMintListener {
    private static final Logger logger = LoggerFactory.getLogger(SolanaMintListener.class);
    
    // pump.fun 程序地址
    private static final String PUMP_FUN_PROGRAM = "PUMP111111111111111111111111111111111111111";
    
    private final String rpcUrl;
    private final OkHttpClient httpClient;
    private final Set<String> seenMints;
    private Consumer<String> onNewMint;
    private boolean isRunning = false;
    private Thread listenerThread;
    
    /**
     * Spring 注入的构造函数，使用带代理配置的 OkHttpClient Bean。
     * RPC URL 从配置读取：sniper.rpc-url 或 solana.rpc.url
     * onNewMint 回调可通过 setter 单独配置。
     */
    @Autowired
    public SolanaMintListener(@Value("${sniper.rpc-url:https://api.mainnet-beta.solana.com}") String rpcUrl,
                              @Qualifier("web3jOkHttpClient") OkHttpClient httpClient) {
        this.rpcUrl = rpcUrl;
        this.httpClient = httpClient;
        this.seenMints = new HashSet<>();
    }

    public void setOnNewMint(Consumer<String> onNewMint) {
        this.onNewMint = onNewMint;
    }
    
    /**
     * 开始监听
     */
    public void start() {
        if (isRunning) {
            logger.warn("监听器已在运行中");
            return;
        }
        
        isRunning = true;
        listenerThread = new Thread(this::listenLoop, "SolanaMintListener");
        listenerThread.setDaemon(true);
        listenerThread.start();
        logger.info("✅ Solana 链上监听启动，RPC: {}", rpcUrl);
    }
    
    /**
     * 停止监听
     */
    public void stop() {
        isRunning = false;
        if (listenerThread != null) {
            listenerThread.interrupt();
        }
        logger.info("Solana 链上监听已停止");
    }
    
    /**
     * 监听循环
     */
    private void listenLoop() {
        while (isRunning) {
            try {
                // 通过 getProgramAccounts 获取 pump.fun 程序相关的账户
                // 这里简化实现，实际应该监听交易日志或使用 WebSocket
                checkForNewMints();
                
                Thread.sleep(2000); // 每 2 秒检查一次
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                logger.error("监听过程中出错", e);
                try {
                    Thread.sleep(5000); // 出错后等待更长时间
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }
    
    /**
     * 检查新 Mint
     */
    private void checkForNewMints() {
        try {
            // 使用 Solana RPC 的 getProgramAccounts 方法
            // 注意：这是一个简化实现，实际生产环境建议使用 WebSocket 订阅
            String requestBody = buildGetProgramAccountsRequest();
            
            Request request = new Request.Builder()
                    .url(rpcUrl)
                    .post(RequestBody.create(requestBody, MediaType.get("application/json")))
                    .build();
            
            try (Response response = httpClient.newCall(request).execute()) {
                if (response.isSuccessful() && response.body() != null) {
                    String responseBody = response.body().string();
                    parseMintResponse(responseBody);
                } else {
                    logger.warn("RPC 请求失败: {}", response.code());
                }
            }
        } catch (IOException e) {
            logger.error("RPC 请求异常", e);
        }
    }
    
    /**
     * 构建 getProgramAccounts 请求
     */
    private String buildGetProgramAccountsRequest() {
        JsonObject request = new JsonObject();
        request.addProperty("jsonrpc", "2.0");
        request.addProperty("id", 1);
        request.addProperty("method", "getProgramAccounts");
        
        JsonArray params = new JsonArray();
        params.add(PUMP_FUN_PROGRAM);
        
        JsonObject config = new JsonObject();
        JsonObject filters = new JsonObject();
        filters.addProperty("dataSize", 165); // Token Mint 账户大小
        JsonArray filtersArray = new JsonArray();
        filtersArray.add(filters);
        config.add("filters", filtersArray);
        
        params.add(config);
        request.add("params", params);
        
        return request.toString();
    }
    
    /**
     * 解析 Mint 响应
     */
    private void parseMintResponse(String responseBody) {
        try {
            JsonObject json = JsonParser.parseString(responseBody).getAsJsonObject();
            
            if (json.has("result")) {
                JsonArray accounts = json.getAsJsonArray("result");
                
                for (JsonElement element : accounts) {
                    JsonObject account = element.getAsJsonObject();
                    if (account.has("pubkey")) {
                        String mint = account.get("pubkey").getAsString();
                        
                        if (!seenMints.contains(mint)) {
                            seenMints.add(mint);
                            logger.info("🔗 链上发现新 Mint: {}", mint);
                            
                            if (onNewMint != null) {
                                onNewMint.accept(mint);
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            logger.error("解析响应失败", e);
        }
    }
    
    /**
     * 更高效的方法：监听交易日志（推荐用于生产环境）
     * 需要 Solana RPC 支持 WebSocket 订阅
     */
    public void listenViaWebSocket() {
        // TODO: 实现 WebSocket 订阅 Solana 交易日志
        // 这样可以实现真正的 0 延迟监听
        logger.info("WebSocket 订阅功能待实现（需要支持 WebSocket 的 RPC 节点）");
    }
}

