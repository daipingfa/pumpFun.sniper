package com.pump.listener.filters;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.pump.listener.chain.AbstractTokenFilter;
import com.pump.listener.chain.FilterContext;
import com.pump.listener.model.TokenEvent;
import lombok.Data;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * DEX Screener 过滤器
 * 优先级：25（在链上过滤之后，链下过滤之前）
 * 功能：使用 DEX Screener API 获取代币数据并进行分析
 */
@Component
public class DexScreenerFilter extends AbstractTokenFilter {
    
    private static final String DEX_SCREENER_API_BASE = "https://api.dexscreener.com/latest/dex";
    
    private final String dexScreenerApiKey;
    private final OkHttpClient httpClient;
    private final boolean enabled;
    
    @Autowired
    public DexScreenerFilter(@Value("${sniper.dexscreener.api-key:}") String dexScreenerApiKey,
                             @Value("${sniper.dexscreener.enabled:true}") boolean enabled,
                             @Qualifier("web3jOkHttpClient") OkHttpClient httpClient) {
        this.dexScreenerApiKey = dexScreenerApiKey;
        this.enabled = enabled;
        this.httpClient = httpClient;
    }
    
    @Override
    public String getName() {
        return "DEX Screener 过滤器";
    }
    
    @Override
    public int getOrder() {
        return 25;
    }
    
    @Override
    protected boolean doFilter(TokenEvent event, FilterContext context) {
        if (!enabled) {
            logger.debug("DEX Screener 检查已禁用，跳过");
            return true;
        }
        
        if (dexScreenerApiKey == null || dexScreenerApiKey.isEmpty()) {
            logger.warn("DEX Screener API Key 未配置，跳过检查");
            context.addWarning("DEX Screener API Key 未配置");
            return true;
        }
        
        DexScreenerResult result = new DexScreenerResult();
        
        try {
            String mint = event.getMint();
            
            // 1. 查询 DEX Screener 数据
            DexScreenerData data = queryDexScreener(mint);
            
            if (data == null) {
                result.addWarning("DEX Screener 中未找到该代币数据（可能是新币）");
                result.setRiskScore(5);
                context.setAttribute("dexScreenerResult", result);
                context.addRiskScore(result.getRiskScore());
                return true; // 新币可能还没有 DEX Screener 数据，不阻止
            }
            
            result.setData(data);
            
            // 2. 分析 DEX Screener 数据
            analyzeDexScreenerData(data, result);
            
            // 3. 计算风险评分
            calculateRiskScore(result);
            
            // 将结果存储到 context
            context.setAttribute("dexScreenerResult", result);
            context.addRiskScore(result.getRiskScore());
            result.getErrors().forEach(context::addError);
            result.getWarnings().forEach(context::addWarning);
            
            logger.info("DEX Screener 检查完成: 风险评分={}, 通过={}", 
                    result.getRiskScore(), result.isPassed());
            
            // 如果未通过，拒绝
            if (!result.isPassed()) {
                context.reject(getName(), String.join("; ", result.getErrors()));
                return false;
            }
            
            return true;
            
        } catch (Exception e) {
            logger.error("DEX Screener 检查失败: {}", event.getMint(), e);
            context.addWarning("DEX Screener 检查异常: " + e.getMessage());
            context.addRiskScore(5);
            return true; // API 调用失败不阻止继续
        }
    }
    
    /**
     * 查询 DEX Screener API
     */
    private DexScreenerData queryDexScreener(String mint) {
        try {
            // DEX Screener API: /tokens/{chainId}/{tokenAddress}
            // Solana chainId 在 DEX Screener 中通常是 "solana"
            String url = String.format("%s/tokens/solana/%s", DEX_SCREENER_API_BASE, mint);
            
            // 如果有 API key，添加到请求头
            Request.Builder requestBuilder = new Request.Builder()
                    .url(url)
                    .get();
            
            if (dexScreenerApiKey != null && !dexScreenerApiKey.isEmpty()) {
                requestBuilder.header("X-API-KEY", dexScreenerApiKey);
            }
            
            Request request = requestBuilder.build();
            
            logger.info("[DEX] 查询 DEX Screener: {}", url);
            
            try (Response response = httpClient.newCall(request).execute()) {
                if (response.isSuccessful() && response.body() != null) {
                    String responseBody = response.body().string();
                    logger.debug("[DEX] DEX Screener 响应: {}", responseBody);
                    
                    JsonObject json = JsonParser.parseString(responseBody).getAsJsonObject();
                    
                    if (json.has("pairs") && json.get("pairs").isJsonArray()) {
                        JsonArray pairs = json.getAsJsonArray("pairs");
                        
                        if (pairs.size() > 0) {
                            // 取第一个 pair（通常是主要交易对）
                            JsonObject pair = pairs.get(0).getAsJsonObject();
                            return parseDexScreenerPair(pair);
                        }
                    }
                    
                    logger.warn("[DEX] DEX Screener 响应中没有找到交易对数据");
                } else {
                    logger.warn("[DEX] DEX Screener API 请求失败，状态码: {}", 
                            response != null ? response.code() : "null");
                }
            }
        } catch (Exception e) {
            logger.error("[DEX] 查询 DEX Screener 失败", e);
        }
        
        return null;
    }
    
    /**
     * 解析 DEX Screener 交易对数据
     */
    private DexScreenerData parseDexScreenerPair(JsonObject pair) {
        DexScreenerData data = new DexScreenerData();
        
        try {
            // 基本信息
            if (pair.has("pairAddress")) {
                data.setPairAddress(pair.get("pairAddress").getAsString());
            }
            
            if (pair.has("baseToken")) {
                JsonObject baseToken = pair.getAsJsonObject("baseToken");
                if (baseToken.has("symbol")) {
                    data.setSymbol(baseToken.get("symbol").getAsString());
                }
                if (baseToken.has("name")) {
                    data.setName(baseToken.get("name").getAsString());
                }
            }
            
            // 价格信息
            if (pair.has("priceUsd")) {
                try {
                    data.setPriceUsd(Double.parseDouble(pair.get("priceUsd").getAsString()));
                } catch (Exception e) {
                    logger.warn("[DEX] 解析价格失败", e);
                }
            }
            
            // 市值
            if (pair.has("fdv")) {
                try {
                    data.setFdv(Double.parseDouble(pair.get("fdv").getAsString()));
                } catch (Exception e) {
                    logger.warn("[DEX] 解析 FDV 失败", e);
                }
            }
            
            // 流动性
            if (pair.has("liquidity")) {
                try {
                    JsonObject liquidity = pair.getAsJsonObject("liquidity");
                    if (liquidity.has("usd")) {
                        data.setLiquidityUsd(Double.parseDouble(liquidity.get("usd").getAsString()));
                    }
                } catch (Exception e) {
                    logger.warn("[DEX] 解析流动性失败", e);
                }
            }
            
            // 24小时交易量
            if (pair.has("volume")) {
                try {
                    JsonObject volume = pair.getAsJsonObject("volume");
                    if (volume.has("h24")) {
                        data.setVolume24h(Double.parseDouble(volume.get("h24").getAsString()));
                    }
                } catch (Exception e) {
                    logger.warn("[DEX] 解析交易量失败", e);
                }
            }
            
            // 价格变化
            if (pair.has("priceChange")) {
                try {
                    JsonObject priceChange = pair.getAsJsonObject("priceChange");
                    if (priceChange.has("h24")) {
                        data.setPriceChange24h(Double.parseDouble(priceChange.get("h24").getAsString()));
                    }
                } catch (Exception e) {
                    logger.warn("[DEX] 解析价格变化失败", e);
                }
            }
            
            // DEX 信息
            if (pair.has("dexId")) {
                data.setDexId(pair.get("dexId").getAsString());
            }
            
            // 创建时间
            if (pair.has("pairCreatedAt")) {
                data.setPairCreatedAt(pair.get("pairCreatedAt").getAsLong());
            }
            
        } catch (Exception e) {
            logger.error("[DEX] 解析 DEX Screener 数据失败", e);
        }
        
        return data;
    }
    
    /**
     * 分析 DEX Screener 数据
     */
    private void analyzeDexScreenerData(DexScreenerData data, DexScreenerResult result) {
        // 1. 检查流动性
        if (data.getLiquidityUsd() > 0) {
            if (data.getLiquidityUsd() < 10000) {
                result.addWarning(String.format("流动性较低: $%.2f (建议 >= $10,000)", data.getLiquidityUsd()));
                result.setRiskScore(result.getRiskScore() + 15);
            } else if (data.getLiquidityUsd() < 50000) {
                result.addWarning(String.format("流动性一般: $%.2f", data.getLiquidityUsd()));
                result.setRiskScore(result.getRiskScore() + 5);
            }
        } else {
            result.addWarning("未找到流动性数据");
            result.setRiskScore(result.getRiskScore() + 10);
        }
        
        // 2. 检查交易量
        if (data.getVolume24h() > 0) {
            if (data.getVolume24h() < 1000) {
                result.addWarning(String.format("24小时交易量较低: $%.2f", data.getVolume24h()));
                result.setRiskScore(result.getRiskScore() + 10);
            }
        }
        
        // 3. 检查价格变化（异常波动）
        if (Math.abs(data.getPriceChange24h()) > 100) {
            result.addWarning(String.format("价格波动异常: %.2f%% (24h)", data.getPriceChange24h()));
            result.setRiskScore(result.getRiskScore() + 20);
        }
        
        // 4. 检查 DEX
        if (data.getDexId() != null && !data.getDexId().isEmpty()) {
            result.setDexInfo("在 " + data.getDexId() + " 上交易");
        }
        
        result.setAnalysisInfo(String.format("流动性: $%.2f, 交易量: $%.2f, 价格变化: %.2f%%", 
                data.getLiquidityUsd(), data.getVolume24h(), data.getPriceChange24h()));
    }
    
    private void calculateRiskScore(DexScreenerResult result) {
        if (result.getRiskScore() > 100) {
            result.setRiskScore(100);
        }
        
        if (result.getRiskScore() >= 50) {
            result.setPassed(false);
        }
    }
    
    /**
     * DEX Screener 数据
     */
    @Data
    public static class DexScreenerData {
        private String pairAddress;
        private String symbol;
        private String name;
        private Double priceUsd;
        private Double fdv; // Fully Diluted Valuation
        private Double liquidityUsd;
        private Double volume24h;
        private Double priceChange24h;
        private String dexId;
        private Long pairCreatedAt;
    }
    
    /**
     * DEX Screener 检查结果
     */
    @Data
    public static class DexScreenerResult {
        private boolean passed = true;
        private int riskScore = 0;
        private List<String> errors = new ArrayList<>();
        private List<String> warnings = new ArrayList<>();
        private DexScreenerData data;
        private String dexInfo = "";
        private String analysisInfo = "";
        
        public void addError(String error) {
            errors.add(error);
            passed = false;
        }
        
        public void addWarning(String warning) {
            warnings.add(warning);
        }
    }
}

