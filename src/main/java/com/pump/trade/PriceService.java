package com.pump.trade;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pump.common.constants.TradeConstants;
import com.pump.trade.config.TradeConfig;
import com.pump.util.OkxApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 价格服务
 * 实时获取代币价格，支持多数据源（DexScreener、Jupiter、PumpFun、OKX）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PriceService {
    
    private final OkHttpClient okHttpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    private final TradeConfig tradeConfig;
    private final OkxApiClient okxApiClient;
    
    // 价格缓存：tokenMint -> (price, timestamp)
    private final ConcurrentHashMap<String, PriceCache> priceCache = new ConcurrentHashMap<>();

    // SOL 价格缓存
    private BigDecimal cachedSolPrice = TradeConstants.DEFAULT_SOL_PRICE_USD;
    private long lastSolPriceTime = 0;


    /**
     * 获取 SOL 的当前 USDT 价格
     */
    public BigDecimal getSolPriceInUsdt() {
        if (System.currentTimeMillis() - lastSolPriceTime < TradeConstants.SOL_PRICE_CACHE_EXPIRE_MS && cachedSolPrice != null) {
            return cachedSolPrice;
        }

        // 使用 DexScreener 查询 SOL (Wrapped SOL)
        String url = "https://api.dexscreener.com/latest/dex/tokens/" + TradeConstants.WRAPPED_SOL_MINT;

        BigDecimal price = performSyncRequest(url, root -> {
            JsonNode pairs = root.get("pairs");
            if (pairs != null && pairs.isArray()) {
                for (JsonNode pair : pairs) {
                    String quote = pair.path("quoteToken").path("symbol").asText("");
                    if ("USDC".equalsIgnoreCase(quote) || "USDT".equalsIgnoreCase(quote)) {
                        String p = pair.path("priceUsd").asText();
                        if (p != null && !p.isEmpty()) {
                            try {
                                return new BigDecimal(p);
                            } catch (NumberFormatException e) {
                                log.warn("解析 SOL 价格失败: {}", p);
                            }
                        }
                    }
                }
            }
            return null;
        }, "DexScreener-SOL", TradeConstants.WRAPPED_SOL_MINT);

        if (price != null) {
            cachedSolPrice = price;
            lastSolPriceTime = System.currentTimeMillis();
        }

        return cachedSolPrice;
    }

    /**
     * 获取代币当前价格（SOL）
     * 同步方法，根据配置的单一数据源查询
     */
    public BigDecimal getPrice(String tokenMint) {
        // 1. 检查缓存
        PriceCache cached = priceCache.get(tokenMint);
        if (cached != null && 
            System.currentTimeMillis() - cached.timestamp < TradeConstants.PRICE_CACHE_EXPIRE_MS) {
            return cached.price;
        }
        
        BigDecimal price = null;
        String source = tradeConfig.getStrategy().getPriceSource();
        if (source == null) source = "PUMPFUN";
        
        switch (source.toUpperCase()) {
            case "DEXSCREENER":
                price = fetchPriceFromDex(tokenMint);
                break;
            case "JUPITER":
                price = fetchPriceFromJupiter(tokenMint);
                break;
            case "OKX":
                price = fetchPriceFromOkx(tokenMint);
                break;
            case "PUMPFUN":
            default:
                price = fetchPriceFromPumpFun(tokenMint);
                break;
        }
        
        // 3. 更新缓存
        if (isValidPrice(price)) {
            priceCache.put(tokenMint, new PriceCache(price, System.currentTimeMillis()));
        }
        
        return price;
    }

    private boolean isValidPrice(BigDecimal price) {
        return price != null && price.compareTo(BigDecimal.ZERO) > 0;
    }

    /**
     * 更新价格缓存（通常由 WebSocket 回调调用）
     */
    public void updatePrice(String tokenMint, BigDecimal price) {
        // 检查是否启用了 WS 价格更新
        if (!tradeConfig.getStrategy().isEnableWsPrice()) {
            return;
        }

        if (isValidPrice(price)) {
            priceCache.put(tokenMint, new PriceCache(price, System.currentTimeMillis()));
            // 更新 SOL 价格缓存 (如果 token 是 SOL)
            if (TradeConstants.WRAPPED_SOL_MINT.equals(tokenMint)) {
                cachedSolPrice = price;
                lastSolPriceTime = System.currentTimeMillis();
            }
        }
    }

    /**
     * 从 DexScreener 获取价格（同步）
     * 注意：移除了之前的递归调用，避免栈溢出
     */
    private BigDecimal fetchPriceFromDex(String tokenMint) {
        String url = "https://api.dexscreener.com/latest/dex/tokens/" + tokenMint;
        return performSyncRequest(url, root -> {
            JsonNode pairs = root.get("pairs");
            if (pairs != null && pairs.isArray() && pairs.size() > 0) {
                JsonNode pair = pairs.get(0);
                JsonNode priceNative = pair.get("priceNative");
                if (priceNative != null) {
                    String priceStr = priceNative.asText();
                    if (priceStr != null && !priceStr.isEmpty()) {
                        try {
                            return new BigDecimal(priceStr);
                        } catch (NumberFormatException e) {
                            log.warn("解析价格失败: mint={}, price={}", tokenMint, priceStr);
                        }
                    }
                }
            }
            // 移除递归调用，直接返回 null，由调用方决定是否重试
            return null;
        }, "DexScreener", tokenMint);
    }

    /**
     * 2. Jupiter API v2 (Sync)
     */
    private BigDecimal fetchPriceFromJupiter(String tokenMint) {
        String url = "https://api.jup.ag/price/v2?ids=" + tokenMint;
        return performSyncRequest(url, root -> {
            JsonNode data = root.get("data");
            if (data != null && data.has(tokenMint)) {
                JsonNode tokenData = data.get(tokenMint);
                JsonNode price = tokenData.get("price");
                if (price != null) return new BigDecimal(price.asText());
            }
            return null;
        }, "Jupiter", tokenMint);
    }

    /**
     * 3. Pump.fun 官方 API (Sync)
     */
    private BigDecimal fetchPriceFromPumpFun(String tokenMint) {
        String url = "https://frontend-api.pump.fun/coins/" + tokenMint;
        return performSyncRequest(url, root -> {
            JsonNode vSolNode = root.get("virtual_sol_reserves");
            JsonNode vTokenNode = root.get("virtual_token_reserves");
            
            if (vSolNode != null && vTokenNode != null) {
                BigDecimal vSol = new BigDecimal(vSolNode.asText());
                BigDecimal vToken = new BigDecimal(vTokenNode.asText());
                
                if (vToken.compareTo(BigDecimal.ZERO) > 0) {
                    return vSol.divide(vToken, 12, java.math.RoundingMode.HALF_UP)
                            .multiply(new BigDecimal("0.001"));
                }
            }
            return null;
        }, "PumpFun", tokenMint);
    }

    /**
     * 通用同步请求处理 helper
     */
    private BigDecimal performSyncRequest(String url, 
                                        java.util.function.Function<JsonNode, BigDecimal> parser, 
                                        String sourceName, String tokenMint) {
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
                .build();

        try (Response response = okHttpClient.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                log.warn("{} 请求失败: code={}, mint={}", sourceName, response.code(), tokenMint);
                return null;
            }
            String body = response.body().string();
            JsonNode root = objectMapper.readTree(body);
            BigDecimal price = parser.apply(root);
            
            if (price != null) {
                log.debug("从 {} 获取到价格: {} SOL, mint={}", sourceName, price, tokenMint);
                return price;
            }
        } catch (Exception e) {
            log.warn("{} 请求异常: mint={}, error={}", sourceName, tokenMint, e.getMessage());
        }
        return null;
    }

    // fetchPriceFromDexAsync (old implementation removed)


    // private BigDecimal fetchPriceFromDex(String tokenMint) ... removed
    
    /**
     * 4. OKX Web3 API (Sync)
     */
    private BigDecimal fetchPriceFromOkx(String tokenMint) {
        TradeConfig.OkxConfig config = tradeConfig.getOkx();
        String chainIndex = config.getChainIndex();
        String body = String.format("[{\"chainIndex\":\"%s\",\"tokenContractAddress\":\"%s\"}]", 
                chainIndex, tokenMint);

        try {
            JsonNode root = okxApiClient.post("/api/v6/dex/market/price", body);
            if (root != null && "0".equals(root.path("code").asText())) {
                JsonNode data = root.path("data");
                if (data.isArray() && data.size() > 0) {
                    String priceStr = data.get(0).path("price").asText();
                    if (priceStr != null && !priceStr.isEmpty()) {
                        return new BigDecimal(priceStr);
                    }
                }
            } else if (root != null) {
                 log.warn("OKX API 返回错误: {}", root.path("msg").asText());
            }
        } catch (Exception e) {
            log.warn("OKX 查询异常: mint={}, error={}", tokenMint, e.getMessage());
        }
        return null;
    }

    /**
     * 清除价格缓存
     */
    public void clearCache(String tokenMint) {
        if (tokenMint != null) {
            priceCache.remove(tokenMint);
        } else {
            priceCache.clear();
        }
    }
    
    /**
     * 价格缓存
     */
    private static class PriceCache {
        final BigDecimal price;
        final long timestamp;
        
        PriceCache(BigDecimal price, long timestamp) {
            this.price = price;
            this.timestamp = timestamp;
        }
    }
}

