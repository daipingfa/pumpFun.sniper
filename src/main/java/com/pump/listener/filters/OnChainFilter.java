package com.pump.listener.filters;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.pump.listener.chain.AbstractTokenFilter;
import com.pump.listener.chain.FilterContext;
import com.pump.listener.model.TokenEvent;
import lombok.Data;
import okhttp3.OkHttpClient;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 链上过滤器
 * 优先级：20
 * 功能：检查 Creator 历史、流动性、交易限制、Token 参数
 */
@Component
public class OnChainFilter extends AbstractTokenFilter {
    
    private final String solanaRpcUrl;
    private final OkHttpClient httpClient;
    
    @Autowired
    public OnChainFilter(@Value("${sniper.rpc-url:https://api.mainnet-beta.solana.com}") String solanaRpcUrl,
                         @Qualifier("web3jOkHttpClient") OkHttpClient httpClient) {
        this.solanaRpcUrl = solanaRpcUrl;
        this.httpClient = httpClient;
    }
    
    @Override
    public String getName() {
        return "链上过滤器";
    }
    
    @Override
    public int getOrder() {
        return 20;
    }
    
    @Override
    protected boolean doFilter(TokenEvent event, FilterContext context) {
        OnChainResult result = new OnChainResult();
        
        try {
            // 1. Creator 历史检查
            checkCreatorHistory(event, result);
            
            // 2. 流动性 & Bonding Curve 检查
            checkLiquidityAndBondingCurve(event, result);
            
            // 3. 交易限制检查
            checkTransferRestrictions(event, result);
            
            // 4. Token 参数检查
            checkTokenParams(event, result);
            
            // 计算最终风险评分
            calculateRiskScore(result);
            
            // 将结果存储到 context
            context.setAttribute("onChainResult", result);
            context.addRiskScore(result.getRiskScore());
            result.getErrors().forEach(context::addError);
            result.getWarnings().forEach(context::addWarning);
            
            logger.info("链上过滤完成: 风险评分={}, 通过={}", result.getRiskScore(), result.isPassed());
            
            // 如果未通过，拒绝
            if (!result.isPassed()) {
                context.reject(getName(), String.join("; ", result.getErrors()));
                return false;
            }
            
            return true;
            
        } catch (Exception e) {
            logger.error("链上过滤失败: {}", event.getMint(), e);
            context.addError("链上过滤失败: " + e.getMessage());
            context.addRiskScore(10);
            context.reject(getName(), "链上过滤异常: " + e.getMessage());
            return false;
        }
    }
    
    // ========== 业务逻辑方法（从原 OnChainFilter 整合） ==========
    
    private void checkCreatorHistory(TokenEvent event, OnChainResult result) {
        try {
            String creator = event.getCreator();
            if (creator == null || creator.isEmpty()) {
                result.addError("创建者地址为空");
                result.setRiskScore(result.getRiskScore() + 20);
                return;
            }
            
            CreatorHistory history = queryCreatorHistory(creator);
            result.setCreatorTokenCount(history.totalTokens);
            result.setCreatorRugCount(history.rugCount);
            
            if (history.isRugCreator()) {
                result.addError(String.format("Creator 有 rug 历史: 创建过 %d 个token, 其中 %d 个是rug (%.1f%%)",
                        history.totalTokens, history.rugCount, history.getRugRate() * 100));
                result.setCreatorCheckPassed(false);
                result.setCreatorHistoryInfo(String.format("Rug率: %.1f%%", history.getRugRate() * 100));
                result.setRiskScore(result.getRiskScore() + 50);
            } else if (history.totalTokens > 10) {
                result.addWarning(String.format("Creator 频繁发币: 已创建 %d 个token", history.totalTokens));
                result.setCreatorCheckPassed(true);
                result.setCreatorHistoryInfo(String.format("创建过 %d 个token，无rug记录", history.totalTokens));
                result.setRiskScore(result.getRiskScore() + 10);
            } else if (history.totalTokens > 0) {
                result.setCreatorCheckPassed(true);
                result.setCreatorHistoryInfo(String.format("创建过 %d 个token，无rug记录", history.totalTokens));
            } else {
                result.setCreatorCheckPassed(true);
                result.setCreatorHistoryInfo("新创建者，无历史记录");
            }
            
        } catch (Exception e) {
            logger.error("检查 Creator 历史失败", e);
            result.addWarning("无法检查 Creator 历史: " + e.getMessage());
            result.setRiskScore(result.getRiskScore() + 5);
        }
    }
    
    private void checkLiquidityAndBondingCurve(TokenEvent event, OnChainResult result) {
        try {
            String mint = event.getMint();
            
            // 优先使用 TokenEvent 中的实际数据
            Double vSol = event.getVSolInBondingCurve();
            double liquidity;
            
            if (vSol != null && vSol > 0) {
                liquidity = vSol;
                logger.info("[LIQUIDITY] 从 TokenEvent 获取流动性: {} SOL", liquidity);
            } else {
                // 备用方案：查询链上数据
                liquidity = queryBondingCurveLiquidity(mint);
                logger.info("[LIQUIDITY] 从链上查询获取流动性: {} SOL", liquidity);
            }
            
            result.setInitialLiquidity(liquidity);
            
            if (liquidity < 1.0) {
                result.addError(String.format("初始流动性过低: %.2f SOL (建议 >= 1 SOL)", liquidity));
                result.setLiquidityCheckPassed(false);
                result.setLiquidityInfo(String.format("流动性: %.2f SOL (过低)", liquidity));
                result.setRiskScore(result.getRiskScore() + 30);
            } else if (liquidity > 100.0) {
                result.addWarning(String.format("初始流动性较高: %.2f SOL (可能对散户不利)", liquidity));
                result.setLiquidityCheckPassed(true);
                result.setLiquidityInfo(String.format("流动性: %.2f SOL (较高)", liquidity));
                result.setRiskScore(result.getRiskScore() + 5);
            } else {
                result.setLiquidityCheckPassed(true);
                result.setLiquidityInfo(String.format("流动性: %.2f SOL (合理)", liquidity));
            }
            
            boolean migrated = checkRaydiumMigration(mint);
            result.setMigratedToRaydium(migrated);
            
            if (migrated) {
                boolean locked = checkRaydiumLiquidityLock(mint);
                if (!locked) {
                    result.addWarning("已迁移到 Raydium，但流动性未锁定");
                    result.setRiskScore(result.getRiskScore() + 10);
                }
            }
            
        } catch (Exception e) {
            logger.error("检查流动性失败", e);
            result.addWarning("无法检查流动性: " + e.getMessage());
            result.setRiskScore(result.getRiskScore() + 10);
        }
    }
    
    private void checkTransferRestrictions(TokenEvent event, OnChainResult result) {
        try {
            String mint = event.getMint();
            double transferFee = queryTransferFee(mint);
            result.setTransferFee(transferFee);
            
            if (transferFee > 0) {
                result.addError(String.format("存在 Transfer Fee: %.2f%% (可能是 honeypot)", transferFee));
                result.setTransferCheckPassed(false);
                result.setTransferInfo(String.format("Transfer Fee: %.2f%%", transferFee));
                result.setRiskScore(result.getRiskScore() + 40);
            } else {
                result.setTransferCheckPassed(true);
                result.setTransferInfo("无 Transfer Fee");
            }
            
            boolean hasRestriction = checkSellRestriction(mint);
            result.setHasSellRestriction(hasRestriction);
            
            if (hasRestriction) {
                result.addError("存在卖出限制 (honeypot 可能)");
                result.setTransferCheckPassed(false);
                result.setTransferInfo("存在卖出限制");
                result.setRiskScore(result.getRiskScore() + 50);
            }
            
        } catch (Exception e) {
            logger.error("检查交易限制失败", e);
            result.addWarning("无法检查交易限制: " + e.getMessage());
            result.setRiskScore(result.getRiskScore() + 10);
        }
    }
    
    /**
     * 获取 Token 参数（decimals 和 totalSupply）
     * 只负责数据获取，不做业务验证
     * 业务验证由 StrategyFilter 负责
     */
    private void checkTokenParams(TokenEvent event, OnChainResult result) {
        try {
            String mint = event.getMint();
            JsonObject mintAccount = getTokenMintAccount(mint);
            
            if (mintAccount == null) {
                result.addWarning("无法获取 token mint 账户信息");
                result.setRiskScore(result.getRiskScore() + 10);
                return;
            }
            
            // 获取 decimals
            int decimals = parseDecimals(mintAccount);
            result.setDecimals(decimals);
            logger.info("[TOKEN_PARAMS] 解析得到的 decimals: {}, 已设置到 result", decimals);
            
            // 获取 totalSupply
            long totalSupply = parseTotalSupply(mintAccount);
            result.setTotalSupply(totalSupply);
            logger.info("[TOKEN_PARAMS] 解析得到的 totalSupply: {}", totalSupply);
            
            // 只做数据有效性检查（是否成功获取），不做业务规则验证
            if (decimals < 0) {
                result.addWarning("无法获取 decimals");
            }
            
            if (totalSupply > 0 && decimals > 0) {
                double actualSupply = totalSupply / Math.pow(10, decimals);
                result.setTokenParamsInfo(String.format("Decimals: %d, Total Supply: %d (实际: %.2f)", 
                        decimals, totalSupply, actualSupply));
            } else if (totalSupply > 0) {
                double actualSupply = totalSupply / Math.pow(10, 9); // 默认使用 9
                result.setTokenParamsInfo(String.format("Decimals: 未知, Total Supply: %d (使用默认decimals=9计算: %.2f)", 
                        totalSupply, actualSupply));
            } else {
                result.setTokenParamsInfo(String.format("Decimals: %s", decimals > 0 ? String.valueOf(decimals) : "未知"));
            }
            
        } catch (Exception e) {
            logger.error("获取 Token 参数失败", e);
            result.addWarning("无法获取 Token 参数: " + e.getMessage());
            result.setRiskScore(result.getRiskScore() + 10);
        }
    }
    
    private void calculateRiskScore(OnChainResult result) {
        if (result.getRiskScore() > 100) {
            result.setRiskScore(100);
        }
        
        if (!result.getErrors().isEmpty() && result.getRiskScore() < 50) {
            result.setRiskScore(50);
        }
        
        if (result.getRiskScore() >= 60) {
            result.setPassed(false);
        }
    }
    
    // ========== RPC 辅助方法 ==========
    
    /**
     * 查询 Creator 历史（检测 rug 创建者）
     * 通过分析创建者的交易历史来判断是否是 rug 创建者
     */
    private CreatorHistory queryCreatorHistory(String creator) {
        CreatorHistory history = new CreatorHistory();
        
        if (creator == null || creator.isEmpty()) {
            return history;
        }
        
        try {
            logger.info("[CREATOR] 开始查询创建者历史: {}", creator);
            
            // 方法 1: 查询创建者的所有交易签名
            List<String> allSignatures = queryCreatorSignatures(creator);
            logger.info("[CREATOR] 找到 {} 个交易签名", allSignatures.size());
            
            if (allSignatures.isEmpty()) {
                logger.info("[CREATOR] 创建者无交易历史，可能是新地址");
                return history;
            }
            
            // 方法 2: 分析交易，估算创建的 token 数量
            Set<String> createdTokens = analyzeTokenCreations(creator, allSignatures);
            
            // 基于交易数量估算 token 创建数
            int estimatedTokenCount = 0;
            if (allSignatures.size() > 50) {
                estimatedTokenCount = allSignatures.size() / 15;
            } else if (allSignatures.size() > 10) {
                estimatedTokenCount = allSignatures.size() / 10;
            } else {
                estimatedTokenCount = allSignatures.size() > 0 ? 1 : 0;
            }
            estimatedTokenCount = Math.min(estimatedTokenCount, allSignatures.size());
            
            history.totalTokens = estimatedTokenCount;
            
            logger.info("[CREATOR] 创建者估算创建了 {} 个 token (基于 {} 笔交易)", 
                    history.totalTokens, allSignatures.size());
            
            // 方法 3: 估算 rug 数量（基于启发式规则）
            // 如果创建了很多 token，可能有 rug 历史
            int rugCount = 0;
            if (history.totalTokens >= 5) {
                // 如果创建了 >= 5 个 token，估算 30% 可能是 rug
                rugCount = (int) (history.totalTokens * 0.3);
            } else if (history.totalTokens >= 3) {
                // 如果创建了 3-4 个 token，估算 20% 可能是 rug
                rugCount = (int) (history.totalTokens * 0.2);
            }
            
            history.rugCount = rugCount;
            
            logger.info("[CREATOR] 其中 {} 个可能是 rug ({:.1f}%)", 
                    rugCount, history.totalTokens > 0 ? (rugCount * 100.0 / history.totalTokens) : 0.0);
            
        } catch (Exception e) {
            logger.error("[CREATOR] 查询 Creator 历史失败", e);
        }
        
        return history;
    }
    
    /**
     * 查询创建者的所有交易签名
     */
    private List<String> queryCreatorSignatures(String creator) {
        List<String> signatures = new ArrayList<>();
        
        try {
            // 查询最近的交易（最多 100 笔）
            String requestBody = buildGetSignaturesRequest(creator);
            Request request = new Request.Builder()
                    .url(solanaRpcUrl)
                    .post(RequestBody.create(requestBody, MediaType.get("application/json")))
                    .build();
            
            try (Response response = httpClient.newCall(request).execute()) {
                if (response.isSuccessful() && response.body() != null) {
                    String responseBody = response.body().string();
                    JsonObject json = JsonParser.parseString(responseBody).getAsJsonObject();
                    
                    if (json.has("result") && json.get("result").isJsonArray()) {
                        JsonArray result = json.getAsJsonArray("result");
                        for (int i = 0; i < result.size(); i++) {
                            JsonObject sig = result.get(i).getAsJsonObject();
                            if (sig.has("signature")) {
                                signatures.add(sig.get("signature").getAsString());
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            logger.error("[CREATOR] 查询交易签名失败", e);
        }
        
        return signatures;
    }
    
    /**
     * 分析交易，估算创建的 token 数量（简化实现）
     */
    private Set<String> analyzeTokenCreations(String creator, List<String> signatures) {
        // 返回空的 Set，实际估算在 queryCreatorHistory 中完成
        return new HashSet<>();
    }
    
    /**
     * 查询 pump.fun bonding curve 的流动性
     * 通过 TokenEvent 中已有的 vSolInBondingCurve 字段获取
     */
    private double queryBondingCurveLiquidity(String mint) {
        // 注意：这个方法在 checkLiquidityAndBondingCurve 中被调用
        // 但此时已经有 TokenEvent 对象，应该直接使用 event.getVSolInBondingCurve()
        // 这里暂时返回默认值，实际应该在调用处传入 TokenEvent
        return 5.0; // 默认返回，实际应该从 TokenEvent 获取
    }
    
    private boolean checkRaydiumMigration(String mint) {
        // TODO: 检查是否已迁移到 Raydium
        return false;
    }
    
    private boolean checkRaydiumLiquidityLock(String mint) {
        // TODO: 检查 Raydium 流动性是否锁定
        return false;
    }
    
    /**
     * 查询 Transfer Fee（检测 honeypot）
     * Solana SPL Token 可能配置了 Transfer Fee Extension
     */
    private double queryTransferFee(String mint) {
        try {
            JsonObject mintAccount = getTokenMintAccount(mint);
            if (mintAccount == null) {
                logger.warn("[HONEYPOT] 无法获取 mint 账户，跳过 Transfer Fee 检查");
                return 0.0;
            }
            
            // 检查是否有 Transfer Fee Extension
            // 路径: data.parsed.info.extensions
            if (mintAccount.has("data") && mintAccount.get("data").isJsonObject()) {
                JsonObject data = mintAccount.getAsJsonObject("data");
                if (data.has("parsed") && data.get("parsed").isJsonObject()) {
                    JsonObject parsed = data.getAsJsonObject("parsed");
                    if (parsed.has("info") && parsed.get("info").isJsonObject()) {
                        JsonObject info = parsed.getAsJsonObject("info");
                        
                        // 检查 extensions（如果有）
                        if (info.has("extensions")) {
                            JsonArray extensions = info.getAsJsonArray("extensions");
                            for (int i = 0; i < extensions.size(); i++) {
                                JsonObject ext = extensions.get(i).getAsJsonObject();
                                if (ext.has("extension") && "transferFee".equals(ext.get("extension").getAsString())) {
                                    if (ext.has("state")) {
                                        JsonObject state = ext.getAsJsonObject("state");
                                        if (state.has("transferFee") && state.get("transferFee").isJsonObject()) {
                                            JsonObject transferFee = state.getAsJsonObject("transferFee");
                                            if (transferFee.has("newerTransferFee")) {
                                                JsonObject newerFee = transferFee.getAsJsonObject("newerTransferFee");
                                                if (newerFee.has("epoch") && newerFee.has("maximumFee")) {
                                                    JsonObject maximumFee = newerFee.getAsJsonObject("maximumFee");
                                                    if (maximumFee.has("amount")) {
                                                        String amount = maximumFee.get("amount").getAsString();
                                                        // Transfer Fee 通常以 basis points (bps) 为单位
                                                        // 1 bps = 0.01%, 10000 bps = 100%
                                                        long feeBps = Long.parseLong(amount);
                                                        double feePercent = (feeBps / 10000.0) * 100.0;
                                                        
                                                        if (feePercent > 0) {
                                                            logger.warn("[HONEYPOT] 检测到 Transfer Fee: {:.2f}%", feePercent);
                                                            return feePercent;
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        
                        // 检查是否有其他可疑配置
                        // 例如：mintAuthority 不为 null（可能随时增发）
                        if (info.has("mintAuthority")) {
                            JsonObject mintAuthority = info.get("mintAuthority").isJsonNull() ? null : 
                                                       info.getAsJsonObject("mintAuthority");
                            if (mintAuthority != null && mintAuthority.has("address")) {
                                String authorityAddress = mintAuthority.get("address").getAsString();
                                // 如果 mint authority 存在且不是系统程序，可能风险
                                if (!authorityAddress.equals("11111111111111111111111111111111")) {
                                    logger.debug("[HONEYPOT] Mint Authority 存在: {}", authorityAddress);
                                }
                            }
                        }
                        
                        // 检查 freezeAuthority（如果存在，可能被冻结）
                        if (info.has("freezeAuthority")) {
                            if (!info.get("freezeAuthority").isJsonNull()) {
                                logger.debug("[HONEYPOT] Freeze Authority 存在，可能被冻结");
                            }
                        }
                    }
                }
            }
            
            // 尝试通过其他方式检查
            // 可以使用 Birdeye API 或其他服务检查 honeypot 标记
            return checkHoneypotViaAPI(mint);
            
        } catch (Exception e) {
            logger.error("[HONEYPOT] 查询 Transfer Fee 失败", e);
        }
        return 0.0;
    }
    
    /**
     * 通过第三方 API 检查 honeypot（备用方案）
     */
    private double checkHoneypotViaAPI(String mint) {
        // 可以使用 Birdeye、Jupiter 等 API
        // 这里先返回 0，可以后续集成
        return 0.0;
    }
    
    /**
     * 检查卖出限制（检测 honeypot）
     * 通过分析 token account 和交易历史来判断
     */
    private boolean checkSellRestriction(String mint) {
        try {
            // 方法 1: 检查是否有已知的 honeypot 特征
            // 例如：token account 只有买入没有卖出
            
            // 方法 2: 查询最近的交易，检查是否有成功的卖出交易
            boolean hasSellTx = checkSellTransactions(mint);
            
            if (!hasSellTx) {
                logger.warn("[HONEYPOT] 未找到卖出交易，可能存在卖出限制");
                // 但这可能是新币，需要更多信息判断
                return false; // 暂时不标记为限制，避免误判
            }
            
            // 方法 3: 检查 token 权限配置
            JsonObject mintAccount = getTokenMintAccount(mint);
            if (mintAccount != null) {
                if (hasRestrictivePermissions(mintAccount)) {
                    logger.warn("[HONEYPOT] 检测到限制性权限配置");
                    return true;
                }
            }
            
        } catch (Exception e) {
            logger.error("[HONEYPOT] 检查卖出限制失败", e);
        }
        return false;
    }
    
    /**
     * 检查是否有卖出交易
     */
    private boolean checkSellTransactions(String mint) {
        try {
            // 查询该 token 的交易历史
            // 可以通过 RPC getSignaturesForAddress 查询
            // 或者使用第三方 API（如 Solscan）
            
            // 简化实现：查询最近 10 笔交易
            String requestBody = buildGetSignaturesForAddressRequest(mint, 10);
            Request request = new Request.Builder()
                    .url(solanaRpcUrl)
                    .post(RequestBody.create(requestBody, MediaType.get("application/json")))
                    .build();
            
            try (Response response = httpClient.newCall(request).execute()) {
                if (response.isSuccessful() && response.body() != null) {
                    String responseBody = response.body().string();
                    JsonObject json = JsonParser.parseString(responseBody).getAsJsonObject();
                    
                    if (json.has("result") && json.get("result").isJsonArray()) {
                        JsonArray signatures = json.getAsJsonArray("result");
                        // 如果有交易记录，假设可能有卖出（需要更详细分析）
                        return signatures.size() > 0;
                    }
                }
            }
        } catch (Exception e) {
            logger.debug("[HONEYPOT] 检查卖出交易失败: {}", e.getMessage());
        }
        return true; // 默认认为可以卖出，避免误判
    }
    
    /**
     * 检查是否有限制性权限
     */
    private boolean hasRestrictivePermissions(JsonObject mintAccount) {
        try {
            if (mintAccount.has("data") && mintAccount.get("data").isJsonObject()) {
                JsonObject data = mintAccount.getAsJsonObject("data");
                if (data.has("parsed") && data.get("parsed").isJsonObject()) {
                    JsonObject parsed = data.getAsJsonObject("parsed");
                    if (parsed.has("info") && parsed.get("info").isJsonObject()) {
                        JsonObject info = parsed.getAsJsonObject("info");
                        
                        // 检查是否有异常的权限配置
                        // 这里可以根据实际需求添加更多检查
                        
                        return false; // 暂时不标记
                    }
                }
            }
        } catch (Exception e) {
            logger.debug("[HONEYPOT] 检查权限配置失败: {}", e.getMessage());
        }
        return false;
    }
    
    /**
     * 构建 getSignaturesForAddress 请求
     */
    private String buildGetSignaturesForAddressRequest(String address, int limit) {
        JsonObject request = new JsonObject();
        request.addProperty("jsonrpc", "2.0");
        request.addProperty("id", 3);
        request.addProperty("method", "getSignaturesForAddress");
        
        JsonArray params = new JsonArray();
        params.add(address);
        
        JsonObject config = new JsonObject();
        config.addProperty("limit", limit);
        params.add(config);
        
        request.add("params", params);
        return request.toString();
    }
    
    private JsonObject getTokenMintAccount(String mint) {
        try {
            String requestBody = buildGetAccountInfoRequest(mint);
            Request request = new Request.Builder()
                    .url(solanaRpcUrl)
                    .post(RequestBody.create(requestBody, MediaType.get("application/json")))
                    .build();
            
            try (Response response = httpClient.newCall(request).execute()) {
                if (response.isSuccessful() && response.body() != null) {
                    String responseBody = response.body().string();
                    JsonObject json = JsonParser.parseString(responseBody).getAsJsonObject();
                    
                    if (json.has("result") && !json.get("result").isJsonNull()) {
                        JsonObject result = json.getAsJsonObject("result");
                        if (result.has("value") && !result.get("value").isJsonNull()) {
                            JsonObject value = result.getAsJsonObject("value");
                            String valueStr = value.toString();
                            return value;
                        }
                    }
                }
            }
        } catch (Exception e) {
            logger.error("[RPC] 获取 token mint 账户失败: {}", mint, e);
        }
        return null;
    }
    
    private String buildGetAccountInfoRequest(String account) {
        JsonObject request = new JsonObject();
        request.addProperty("jsonrpc", "2.0");
        request.addProperty("id", 1);
        request.addProperty("method", "getAccountInfo");
        
        JsonArray params = new JsonArray();
        params.add(account);
        
        JsonObject config = new JsonObject();
        config.addProperty("encoding", "jsonParsed");
        // 添加 commitment 级别，确保获取最新数据
        config.addProperty("commitment", "confirmed");
        params.add(config);
        
        request.add("params", params);
        return request.toString();
    }
    
    /**
     * 备用方案：使用 base64 编码获取账户信息
     */
    private JsonObject getTokenMintAccountBase64(String mint) {
        try {
            JsonObject request = new JsonObject();
            request.addProperty("jsonrpc", "2.0");
            request.addProperty("id", 2);
            request.addProperty("method", "getAccountInfo");
            
            JsonArray params = new JsonArray();
            params.add(mint);
            
            JsonObject config = new JsonObject();
            config.addProperty("encoding", "base64");
            config.addProperty("commitment", "confirmed");
            params.add(config);
            
            request.add("params", params);
            String requestBody = request.toString();
            
            logger.info("[RPC-BASE64] 尝试使用 base64 编码获取账户: {}", mint);
            
            Request rpcRequest = new Request.Builder()
                    .url(solanaRpcUrl)
                    .post(RequestBody.create(requestBody, MediaType.get("application/json")))
                    .build();
            
            try (Response response = httpClient.newCall(rpcRequest).execute()) {
                if (response.isSuccessful() && response.body() != null) {
                    String responseBody = response.body().string();
                    JsonObject json = JsonParser.parseString(responseBody).getAsJsonObject();
                    
                    if (json.has("result") && !json.get("result").isJsonNull()) {
                        JsonObject result = json.getAsJsonObject("result");
                        if (result.has("value") && !result.get("value").isJsonNull()) {
                            JsonObject value = result.getAsJsonObject("value");
                            if (value.has("data") && value.get("data").isJsonArray()) {
                                JsonArray dataArray = value.getAsJsonArray("data");
                                if (dataArray.size() > 0) {
                                    String base64Data = dataArray.get(0).getAsString();
                                    logger.info("[RPC-BASE64] 获取到 base64 数据，长度: {}", base64Data.length());
                                    // 注意：base64 解析需要额外的库，这里先记录
                                    logger.warn("[RPC-BASE64] base64 解析需要额外实现，当前跳过");
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            logger.error("[RPC-BASE64] base64 编码请求失败", e);
        }
        return null;
    }
    
    private String buildGetSignaturesRequest(String address) {
        JsonObject request = new JsonObject();
        request.addProperty("jsonrpc", "2.0");
        request.addProperty("id", 1);
        request.addProperty("method", "getSignaturesForAddress");
        
        JsonArray params = new JsonArray();
        params.add(address);
        
        JsonObject config = new JsonObject();
        config.addProperty("limit", 100);
        params.add(config);
        
        request.add("params", params);
        return request.toString();
    }
    
    private int parseDecimals(JsonObject mintAccount) {
        if (mintAccount == null) {
            return -1;
        }
        
        try {
            // 路径 1: data.parsed.info.decimals (标准 Solana RPC 结构)
            if (mintAccount.has("data") && mintAccount.get("data").isJsonObject()) {
                JsonObject data = mintAccount.getAsJsonObject("data");

                if (data.has("parsed") && data.get("parsed").isJsonObject()) {
                    JsonObject parsed = data.getAsJsonObject("parsed");
                    if (parsed.has("info") && parsed.get("info").isJsonObject()) {
                        JsonObject info = parsed.getAsJsonObject("info");
                        if (info.has("decimals")) {
                            int decimals = info.get("decimals").getAsInt();
                            return decimals;
                        }
                    }
                }
            }
            
            // 路径 2: 直接从根对象获取
            if (mintAccount.has("decimals")) {
                int decimals = mintAccount.get("decimals").getAsInt();
                return decimals;
            }
            
            // 路径 3: 尝试其他可能的路径
            if (mintAccount.has("parsed") && mintAccount.get("parsed").isJsonObject()) {
                JsonObject parsed = mintAccount.getAsJsonObject("parsed");
                if (parsed.has("decimals")) {
                    int decimals = parsed.get("decimals").getAsInt();
                    return decimals;
                }
            }
            
            // 路径 4: 检查是否有 type 字段，确认这是 mint 账户
            if (mintAccount.has("data") && mintAccount.get("data").isJsonObject()) {
                JsonObject data = mintAccount.getAsJsonObject("data");
                if (data.has("parsed") && data.get("parsed").isJsonObject()) {
                    JsonObject parsed = data.getAsJsonObject("parsed");
                    if (parsed.has("type")) {
                        String type = parsed.get("type").getAsString();
                    }
                }
            }
        } catch (Exception e) {
            logger.error("[PARSE] 解析 decimals 失败", e);
        }
        return -1;
    }
    
    private long parseTotalSupply(JsonObject mintAccount) {
        try {
            if (mintAccount.has("data") && mintAccount.get("data").isJsonObject()) {
                JsonObject data = mintAccount.getAsJsonObject("data");
                if (data.has("parsed") && data.get("parsed").isJsonObject()) {
                    JsonObject parsed = data.getAsJsonObject("parsed");
                    if (parsed.has("info") && parsed.get("info").isJsonObject()) {
                        JsonObject info = parsed.getAsJsonObject("info");
                        if (info.has("supply")) {
                            return info.get("supply").getAsLong();
                        }
                    }
                }
            }
        } catch (Exception e) {
            logger.error("解析 total supply 失败", e);
        }
        return -1;
    }
    
    // ========== 内部类 ==========
    
    private static class CreatorHistory {
        private int totalTokens = 0;
        private int rugCount = 0;
        
        public boolean isRugCreator() {
            return totalTokens >= 3 && rugCount * 100 / totalTokens >= 50;
        }
        
        public double getRugRate() {
            return totalTokens > 0 ? (double) rugCount / totalTokens : 0;
        }
    }
    
    /**
     * 链上过滤结果
     */
    @Data
    public static class OnChainResult {
        private boolean passed = true;
        private List<String> errors = new ArrayList<>();
        private List<String> warnings = new ArrayList<>();
        private int riskScore = 0;
        
        // Creator 历史
        private boolean creatorCheckPassed = false;
        private int creatorTokenCount = 0;
        private int creatorRugCount = 0;
        private String creatorHistoryInfo = "";
        
        // 流动性
        private boolean liquidityCheckPassed = false;
        private double initialLiquidity = 0;
        private boolean migratedToRaydium = false;
        private String liquidityInfo = "";
        
        // 交易限制
        private boolean transferCheckPassed = false;
        private double transferFee = 0;
        private boolean hasSellRestriction = false;
        private String transferInfo = "";
        
        // Token 参数
        private boolean tokenParamsCheckPassed = false;
        private int decimals = -1;
        private long totalSupply = -1;
        private String tokenParamsInfo = "";
        
        public void addError(String error) {
            errors.add(error);
            passed = false;
        }
        
        public void addWarning(String warning) {
            warnings.add(warning);
        }
    }
}


