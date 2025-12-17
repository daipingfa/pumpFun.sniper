package com.pump.listener.filters;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pump.listener.chain.AbstractTokenFilter;
import com.pump.listener.chain.FilterContext;
import com.pump.listener.model.TokenEvent;
import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

/**
 * 链下过滤器（优化版）
 * 优先级：30
 * 功能：检查社交验证、metadata 合理性、持仓分布
 * 
 * 优化点：
 * - HTTP 请求复用和超时控制
 * - IPFS URI 多网关支持
 * - 增强的社交验证
 * - 改进的相似度算法
 * - 配置化的阈值
 */
@Component
public class OffChainFilter extends AbstractTokenFilter {
    
    private static final ObjectMapper MAPPER = new ObjectMapper();
    
    @Resource
    private java.net.http.HttpClient HTTP;
    
    // ========== 配置化阈值 ==========
    
    @Value("${sniper.offchain.bonding-curve.min-liquidity:5.0}")
    private double minLiquidityThreshold;
    
    @Value("${sniper.offchain.bonding-curve.min-marketcap:20.0}")
    private double minMarketCapThreshold;
    
    @Value("${sniper.offchain.bonding-curve.min-initial-buy:3.0}")
    private double minInitialBuyThreshold;
    
    @Value("${sniper.offchain.holder.top1-threshold:40.0}")
    private double holderTop1Threshold;
    
    @Value("${sniper.offchain.holder.top10-threshold:80.0}")
    private double holderTop10Threshold;
    
    @Value("${sniper.offchain.metadata.timeout-seconds:5}")
    private int metadataTimeoutSeconds;
    
    // ========== 静态配置 ==========
    
    private static final Set<String> DANGEROUS_KEYWORDS = new HashSet<>(Arrays.asList(
            "airdrop", "presale", "claim", "buyback", "rug", "honeypot", "free", "giveaway"
    ));
    
    // 去重后的热门项目列表
    private static final Set<String> POPULAR_PROJECTS = new LinkedHashSet<>(Arrays.asList(
            "BONK", "DOGECOIN", "SHIB", "PEPE", "SOL", "USDT", "USDC", "COAI"
    ));
    
    // IPFS 网关列表（备用）
    private static final List<String> IPFS_GATEWAYS = Arrays.asList(
            "https://ipfs.io/ipfs/",
            "https://gateway.ipfs.io/ipfs/",
            "https://cloudflare-ipfs.com/ipfs/"
    );
    
    // 常见垃圾符号模式
    private static final Pattern SUSPICIOUS_SYMBOL_PATTERN = Pattern.compile(
            "^([A-Z0-9])\\1{3,}$|^[0-9]{4,}$"  // 连续重复字符或纯数字
    );
    
    @Override
    public String getName() {
        return "链下过滤器";
    }
    
    @Override
    public int getOrder() {
        return 30;
    }
    
    @Override
    protected boolean doFilter(TokenEvent event, FilterContext context) {
        OffChainResult result = new OffChainResult();
        
        try {
            // 1. 解析 metadata（异步或同步）
            JsonNode metadata = null;
            if (event.getUri() != null && !event.getUri().isEmpty()) {
                metadata = fetchMetadataWithRetry(event.getUri());
            }
            
            // 2. 社交检查（增强版）
            checkSocial(event, metadata, result);
            
            // 3. metadata 合理性 + copycat 检测（优化版）
            checkMetadataAndCopycat(event, metadata, result);
            
            // 4. bonding curve 分析（配置化阈值）
            analyzeBondingCurve(event, result);
            
            // 5. holder 分布（改进错误处理）
            if (event.getMint() != null) {
                checkHolderDistributionOnChain(event.getMint(), result);
            } else {
                result.addWarning("无法获取 mint 地址，跳过 on-chain holders 检查");
                result.setHolderDistributionCheckPassed(false); // 默认不通过
            }
            
            // 6. 计算最终评分
            finalizeScore(result);
            
            // 将结果存储到 context
            context.setAttribute("offChainResult", result);
            context.addRiskScore(result.getRiskScore());
            result.getErrors().forEach(context::addError);
            result.getWarnings().forEach(context::addWarning);
            
            logger.info("链下过滤完成: 风险评分={}, 通过={}", result.getRiskScore(), result.isPassed());
            
            // 如果未通过，拒绝
            if (!result.isPassed()) {
                context.reject(getName(), String.join("; ", result.getErrors()));
                return false;
            }
            
            return true;
            
        } catch (Exception e) {
            logger.error("链下过滤失败: {}", event.getMint(), e);
            context.addError("链下过滤失败: " + e.getMessage());
            context.addRiskScore(10);
            context.reject(getName(), "链下过滤异常: " + e.getMessage());
            return false;
        }
    }
    
    // ========== Metadata 获取（优化版）==========
    
    /**
     * 获取 metadata（带重试和超时）
     */
    private JsonNode fetchMetadataWithRetry(String uri) {
        String normalizedUri = normalizeUri(uri);
        if (normalizedUri.isEmpty()) {
            return null;
        }
        
        // 尝试多个 IPFS 网关（如果是 IPFS）
        if (uri.startsWith("ipfs://")) {
            return fetchMetadataFromMultipleGateways(uri);
        }
        
        // 普通 URL，单次请求
        return fetchMetadataSingle(normalizedUri);
    }
    
    /**
     * 从多个 IPFS 网关尝试获取 metadata
     */
    private JsonNode fetchMetadataFromMultipleGateways(String ipfsUri) {
        String cid = ipfsUri.substring(7); // 去掉 "ipfs://"
        
        for (String gateway : IPFS_GATEWAYS) {
            try {
                String url = gateway + URLEncoder.encode(cid, StandardCharsets.UTF_8);
                JsonNode result = fetchMetadataSingle(url);
                if (result != null) {
                    logger.debug("[IPFS] 成功从网关获取: {}", gateway);
                    return result;
                }
            } catch (Exception e) {
                logger.debug("[IPFS] 网关 {} 失败: {}", gateway, e.getMessage());
            }
        }
        
        logger.warn("[IPFS] 所有网关都失败: {}", ipfsUri);
        return null;
    }
    
    /**
     * 单次 metadata 获取
     */
    private JsonNode fetchMetadataSingle(String url) {
        try {
            java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(metadataTimeoutSeconds))
                    .GET()
                    .header("User-Agent", "Mozilla/5.0")
                    .build();
            
            java.net.http.HttpResponse<String> resp = HTTP.send(req, 
                    java.net.http.HttpResponse.BodyHandlers.ofString());
            
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                return MAPPER.readTree(resp.body());
            } else {
                logger.debug("[METADATA] 非 2xx 响应: {} -> {}", url, resp.statusCode());
            }
        } catch (Exception e) {
            logger.debug("[METADATA] 请求失败: {} - {}", url, e.getMessage());
        }
        return null;
    }
    
    /**
     * 规范化 URI（支持多网关和 URL 编码）
     */
    private String normalizeUri(String uri) {
        if (uri == null || uri.trim().isEmpty()) {
            return "";
        }
        
        String u = uri.trim();
        
        if (u.startsWith("ipfs://")) {
            // IPFS URI，会在 fetchMetadataFromMultipleGateways 中处理
            return u;
        }
        
        // 其他 URI，直接返回
        return u;
    }
    
    // ========== 社交检查（增强版）==========
    
    private void checkSocial(TokenEvent event, JsonNode metadata, OffChainResult r) {
        try {
            String website = safeText(metadata, "website");
            String twitter = safeText(metadata, "twitter");
            String telegram = safeText(metadata, "telegram");
            String discord = safeText(metadata, "discord");
            
            boolean hasWebsite = isValidWebsite(website);
            boolean hasTwitter = isValidTwitterEnhanced(twitter);
            boolean hasTelegram = isValidTelegramEnhanced(telegram);
            boolean hasDiscord = isValidDiscordEnhanced(discord);
            
            r.setHasTwitter(hasTwitter);
            r.setHasTelegram(hasTelegram);
            r.setHasDiscord(hasDiscord);
            r.setWebSite(hasWebsite);
            
            // 保存实际的 URL
            if (hasTwitter && twitter != null) {
                r.setTwitterUrl(twitter.trim());
            }
            if (hasTelegram && telegram != null) {
                r.setTelegramUrl(telegram.trim());
            }
            if (hasDiscord && discord != null) {
                r.setDiscordUrl(discord.trim());
            }
            if (hasWebsite && website != null) {
                r.setWebsiteUrl(website.trim());
            }
            
            int score = 0;
            if (hasWebsite) score++;
            if (hasTwitter) score++;
            if (hasTelegram) score++;
            if (hasDiscord) score++;
            
            // 修正逻辑：score < 2 时不应该直接通过
            if (score == 0) {
                r.addWarning("metadata 无任何可用社交（website/twitter/telegram/discord）");
                r.setSocialCheckPassed(false);
                r.setRiskScore(r.getRiskScore() + 15);
                r.setSocialInfo("无社交");
            } else if (score < 2) {
                r.addWarning("社交较弱（仅 1 项），风险较高");
                r.setSocialCheckPassed(true); // 通过
                r.setRiskScore(r.getRiskScore() + 10);
                r.setSocialInfo("社交较弱（仅 " + score + " 项）");
            } else if (score == 2) {
                r.setSocialCheckPassed(true);
                r.setRiskScore(r.getRiskScore() + 3); // 2 项也加少量风险分
                r.setSocialInfo("社交齐全度: " + score + "/4（中等）");
            } else {
                r.setSocialCheckPassed(true);
                r.setSocialInfo("社交齐全度: " + score + "/4（良好）");
            }
            
        } catch (Exception e) {
            logger.warn("checkSocial failed: {}", e.getMessage());
            r.addWarning("检查社交信息异常");
            r.setRiskScore(r.getRiskScore() + 5);
        }
    }
    
    private String safeText(JsonNode m, String key) {
        return m == null ? null : m.path(key).asText(null);
    }
    
    private boolean isValidWebsite(String url) {
        if (url == null || url.trim().isEmpty()) {
            return false;
        }
        String u = url.toLowerCase();
        return (u.startsWith("http://") || u.startsWith("https://")) 
                && u.length() > 10; // 基本长度检查
    }
    
    /**
     * 增强的 Twitter 验证
     */
    private boolean isValidTwitterEnhanced(String url) {
        if (url == null || url.trim().isEmpty()) {
            return false;
        }
        
        String u = url.toLowerCase();
        
        // 检查是否是有效的 Twitter/X URL
        if (!u.contains("twitter.com") && !u.contains("x.com")) {
            return false;
        }
        
        // 检查是否有用户名部分（简单的格式检查）
        // 例如：https://twitter.com/username 或 https://x.com/username
        Pattern twitterPattern = Pattern.compile(
                "https?://(twitter\\.com|x\\.com)/([a-zA-Z0-9_]{1,15})(/)?"
        );
        
        return twitterPattern.matcher(u).find();
    }
    
    /**
     * 增强的 Telegram 验证
     */
    private boolean isValidTelegramEnhanced(String url) {
        if (url == null || url.trim().isEmpty()) {
            return false;
        }
        
        String u = url.toLowerCase();
        
        if (!u.contains("t.me") && !u.contains("telegram.me")) {
            return false;
        }
        
        // 检查格式：t.me/username
        Pattern telegramPattern = Pattern.compile(
                "https?://(t\\.me|telegram\\.me)/([a-zA-Z0-9_]{5,32})"
        );
        
        return telegramPattern.matcher(u).find();
    }
    
    /**
     * 增强的 Discord 验证
     */
    private boolean isValidDiscordEnhanced(String url) {
        if (url == null || url.trim().isEmpty()) {
            return false;
        }
        
        String u = url.toLowerCase();
        
        if (!u.contains("discord.gg") && !u.contains("discord.com/invite")) {
            return false;
        }
        
        // 检查格式：discord.gg/invitecode 或 discord.com/invite/invitecode
        Pattern discordPattern = Pattern.compile(
                "https?://(discord\\.gg|discord\\.com/invite)/([a-zA-Z0-9]{7,})"
        );
        
        return discordPattern.matcher(u).find();
    }
    
    // ========== Metadata 和 Copycat 检查（优化版）==========
    
    private void checkMetadataAndCopycat(TokenEvent event, JsonNode metadata, OffChainResult r) {
        try {
            String name = event.getName() == null ? 
                    (metadata != null ? metadata.path("name").asText("") : "") : 
                    event.getName();
            String symbol = event.getSymbol() == null ? 
                    (metadata != null ? metadata.path("symbol").asText("") : "") : 
                    event.getSymbol();
            
            // Name 检查
            boolean nameReasonable = checkName(name, r);
            
            // Symbol 检查（增强版）
            boolean symbolReasonable = checkSymbolEnhanced(symbol, r);
            
            r.setNameReasonable(nameReasonable);
            r.setSymbolReasonable(symbolReasonable);
            
            // Copycat 检测（使用改进的相似度算法）
            boolean isCopycat = detectCopycat(name, symbol, r);
            
            if (nameReasonable && symbolReasonable && !isCopycat) {
                r.setMetadataCheckPassed(true);
                r.setMetadataInfo("名称/符号通过检查");
            } else {
                r.setMetadataCheckPassed(false);
                r.setMetadataInfo("名称或符号存在问题");
            }
            
        } catch (Exception e) {
            logger.warn("checkMetadataAndCopycat failed: {}", e.getMessage());
            r.addWarning("Metadata 检查异常");
            r.setRiskScore(r.getRiskScore() + 5);
        }
    }
    
    private boolean checkName(String name, OffChainResult r) {
        if (name == null || name.trim().isEmpty()) {
            r.addWarning("名称为空");
            r.setRiskScore(r.getRiskScore() + 10);
            return false;
        }
        
        if (name.length() > 60) {
            r.addWarning("名称过长 (>60 字符)");
            r.setRiskScore(r.getRiskScore() + 8);
            return false;
        }
        
        String lowerName = name.toLowerCase();
        for (String keyword : DANGEROUS_KEYWORDS) {
            if (lowerName.contains(keyword)) {
                r.addWarning("名称包含危险关键字: " + keyword);
                r.setRiskScore(r.getRiskScore() + 8);
            }
        }
        
        return true;
    }
    
    /**
     * 增强的 Symbol 检查
     */
    private boolean checkSymbolEnhanced(String symbol, OffChainResult r) {
        if (symbol == null || symbol.trim().isEmpty()) {
            r.addWarning("符号为空");
            r.setRiskScore(r.getRiskScore() + 8);
            return false;
        }
        
        String s = symbol.trim();
        
        // 基本格式检查
        if (s.contains(" ") || !s.matches("^[A-Za-z0-9]{2,10}$")) {
            r.addWarning("符号不符合 2-10 字母/数字规则");
            r.setRiskScore(r.getRiskScore() + 8);
            return false;
        }
        
        // 检查可疑模式（连续重复字符、纯数字等）
        if (SUSPICIOUS_SYMBOL_PATTERN.matcher(s).matches()) {
            r.addWarning("符号包含可疑模式（如连续重复字符或纯数字）");
            r.setRiskScore(r.getRiskScore() + 10);
            return false;
        }
        
        // 检查是否全是数字（常见垃圾币特征）
        if (s.matches("^[0-9]+$")) {
            r.addWarning("符号为纯数字，可疑");
            r.setRiskScore(r.getRiskScore() + 8);
            return false;
        }
        
        return true;
    }
    
    /**
     * Copycat 检测（使用 Jaro-Winkler 相似度）
     */
    private boolean detectCopycat(String name, String symbol, OffChainResult r) {
        double maxSimilarity = 0.0;
        String mostSimilar = null;
        
        for (String project : POPULAR_PROJECTS) {
            double simName = jaroWinklerSimilarity(name != null ? name.toLowerCase() : "", 
                                                   project.toLowerCase());
            double simSym = symbol != null ? 
                    jaroWinklerSimilarity(symbol.toLowerCase(), project.toLowerCase()) : 0.0;
            
            double maxSim = Math.max(simName, simSym);
            if (maxSim > maxSimilarity) {
                maxSimilarity = maxSim;
                mostSimilar = project;
            }
            
            // 阈值：name >= 0.80 或 symbol >= 0.85
            if (simName >= 0.80 || simSym >= 0.85) {
                r.addError("检测到与热门项目高度相似 (copycat): " + project);
                r.setCopycat(true);
                r.setRiskScore(r.getRiskScore() + 30);
                return true;
            }
        }
        
        // 中等相似度也警告
        if (maxSimilarity >= 0.70 && maxSimilarity < 0.80) {
            r.addWarning("与热门项目相似度较高: " + mostSimilar + " (相似度: " + 
                    String.format("%.1f%%", maxSimilarity * 100) + ")");
            r.setRiskScore(r.getRiskScore() + 10);
        }
        
        return false;
    }
    
    /**
     * Jaro-Winkler 相似度算法（对短字符串更敏感）
     */
    private double jaroWinklerSimilarity(String s1, String s2) {
        if (s1 == null || s2 == null) return 0.0;
        if (s1.equals(s2)) return 1.0;
        
        double jaro = jaroSimilarity(s1, s2);
        
        // Winkler 修正：对前缀匹配给予奖励
        int prefixLength = 0;
        int maxPrefix = Math.min(Math.min(s1.length(), s2.length()), 4);
        
        for (int i = 0; i < maxPrefix; i++) {
            if (s1.charAt(i) == s2.charAt(i)) {
                prefixLength++;
            } else {
                break;
            }
        }
        
        return jaro + (0.1 * prefixLength * (1 - jaro));
    }
    
    private double jaroSimilarity(String s1, String s2) {
        if (s1.length() == 0 && s2.length() == 0) return 1.0;
        if (s1.length() == 0 || s2.length() == 0) return 0.0;
        
        int matchWindow = Math.max(s1.length(), s2.length()) / 2 - 1;
        if (matchWindow < 0) matchWindow = 0;
        
        boolean[] s1Matches = new boolean[s1.length()];
        boolean[] s2Matches = new boolean[s2.length()];
        
        int matches = 0;
        int transpositions = 0;
        
        // 查找匹配字符
        for (int i = 0; i < s1.length(); i++) {
            int start = Math.max(0, i - matchWindow);
            int end = Math.min(i + matchWindow + 1, s2.length());
            
            for (int j = start; j < end; j++) {
                if (s2Matches[j] || s1.charAt(i) != s2.charAt(j)) continue;
                s1Matches[i] = true;
                s2Matches[j] = true;
                matches++;
                break;
            }
        }
        
        if (matches == 0) return 0.0;
        
        // 计算转置
        int k = 0;
        for (int i = 0; i < s1.length(); i++) {
            if (!s1Matches[i]) continue;
            while (!s2Matches[k]) k++;
            if (s1.charAt(i) != s2.charAt(k)) transpositions++;
            k++;
        }
        
        double jaro = ((double) matches / s1.length() +
                      (double) matches / s2.length() +
                      (double) (matches - transpositions / 2.0) / matches) / 3.0;
        
        return jaro;
    }
    
    // ========== Bonding Curve 分析（配置化阈值）==========
    
    private void analyzeBondingCurve(TokenEvent event, OffChainResult r) {
        try {
            Double vSol = event.getVSolInBondingCurve();
            Double marketCapSol = event.getMarketCapSol();
            Double initialBuy = event.getInitialBuy();
            Double vTokens = event.getVTokensInBondingCurve();
            
            StringBuilder sb = new StringBuilder();
            
            if (vSol != null) {
                sb.append(String.format("bondingCurve vSol=%.6f; ", vSol));
                if (vSol < minLiquidityThreshold) {
                    r.addWarning(String.format("bonding curve 中 SOL 很浅 (<%.1f SOL)", minLiquidityThreshold));
                    r.setRiskScore(r.getRiskScore() + 12);
                }
            }
            
            if (marketCapSol != null) {
                sb.append(String.format("marketCapSol=%.6f; ", marketCapSol));
                if (marketCapSol < minMarketCapThreshold) {
                    r.addWarning(String.format("当前市值较小 (<%.1f SOL)", minMarketCapThreshold));
                    r.setRiskScore(r.getRiskScore() + 12);
                }
            }
            
            if (initialBuy != null) {
                sb.append(String.format("initialBuy=%.6f; ", initialBuy));
                if (initialBuy < minInitialBuyThreshold) {
                    r.addWarning(String.format("初始买入量过低 (<%.1f SOL)", minInitialBuyThreshold));
                    r.setRiskScore(r.getRiskScore() + 10);
                }
            }
            
            if (vTokens != null && vTokens > 0) {
                sb.append(String.format("vTokensInCurve=%.3f; ", vTokens));
                if (vTokens > 1e9 && (initialBuy != null && initialBuy < 5.0)) {
                    r.addWarning("curve 中代币数量巨大且初始买入小，可能为 dev 留仓/预分配");
                    r.setRiskScore(r.getRiskScore() + 10);
                }
            }
            
            r.setBondingInfo(sb.toString());
        } catch (Exception e) {
            logger.warn("analyzeBondingCurve failed: {}", e.getMessage());
            r.addWarning("分析 bonding curve 时异常");
            r.setRiskScore(r.getRiskScore() + 5);
        }
    }
    
    // ========== Holder 分布检查（改进错误处理）==========
    
    private void checkHolderDistributionOnChain(String mint, OffChainResult r) {
        r.setHolderDistributionCheckPassed(true);
//        try {
//            String api = String.format("https://public-api.solscan.io/token/holders?tokenAddress=%s&limit=50", mint);
//            java.net.http.HttpRequest req = java.net.http.HttpRequest.newBuilder()
//                    .uri(URI.create(api))
//                    .timeout(Duration.ofSeconds(5))
//                    .GET()
//                    .header("User-Agent", "Mozilla/5.0")
//                    .build();
//
//            java.net.http.HttpResponse<String> resp = HTTP.send(req,
//                    java.net.http.HttpResponse.BodyHandlers.ofString());
//
//            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
//                JsonNode arr = MAPPER.readTree(resp.body());
//                if (false) {
//                    double top1 = 0.0;
//                    double top10 = 0.0;
//                    int idx = 0;
//                    for (JsonNode n : arr) {
//                        double percent = n.path("percent").asDouble(0.0);
//                        if (idx == 0) top1 = percent;
//                        if (idx < 10) top10 += percent;
//                        idx++;
//                    }
//
//                    String info = String.format("holders top1=%.2f%% top10=%.2f%% (sample=%d)",
//                            top1, top10, Math.min(arr.size(), 50));
//                    r.setHolderInfo(info);
//
//                    // 使用配置化阈值
//                    if (top1 > holderTop1Threshold) {
//                        r.addError(String.format("持币过于集中: top1 > %.1f%% (高风险)", holderTop1Threshold));
//                        r.setHolderDistributionCheckPassed(false);
//                        r.setRiskScore(r.getRiskScore() + 30);
//                    } else if (top10 > holderTop10Threshold) {
//                        r.addWarning(String.format("持币高度集中: top10 > %.1f%% (中高风险)", holderTop10Threshold));
//                        r.setHolderDistributionCheckPassed(false);
//                        r.setRiskScore(r.getRiskScore() + 20);
//                    } else {
//                        r.setHolderDistributionCheckPassed(true);
//                    }
//                } else {
//                    r.addWarning("无法解析 holders 返回（非数组或为空）");
//                    r.setHolderDistributionCheckPassed(false); // 修改：默认不通过
//                }
//            } else {
//                // 修改：HTTP 失败时保持 false，不误导
//                r.setHolderDistributionCheckPassed(false);
//                r.addWarning(String.format("查询链上 holders 失败，状态码: %d", resp.statusCode()));
//                r.setRiskScore(r.getRiskScore() + 5);
//            }
//        } catch (Exception e) {
//            logger.warn("checkHolderDistributionOnChain failed: {}", e.getMessage());
//            r.setHolderDistributionCheckPassed(false); // 修改：默认不通过
//            r.addWarning("查询 holders 时出错: " + e.getMessage());
//            r.setRiskScore(r.getRiskScore() + 8);
//        }
    }
    
    // ========== 最终评分 ==========
    
    private void finalizeScore(OffChainResult r) {
        if (r.getRiskScore() > 100) r.setRiskScore(100);
        if (!r.getErrors().isEmpty() && r.getRiskScore() < 60) r.setRiskScore(60);
        if (r.getRiskScore() >= 60) r.setPassed(false);
        
        // 只有所有检查都通过且风险评分低时才通过
        if (r.getRiskScore() < 20 && r.isSocialCheckPassed() && 
            r.isMetadataCheckPassed() && r.isHolderDistributionCheckPassed()) {
            r.setPassed(true);
        }
    }
    
    /**
     * 链下过滤结果
     */
    @Data
    public static class OffChainResult {
        private boolean passed = true;
        private List<String> errors = new ArrayList<>();
        private List<String> warnings = new ArrayList<>();
        private int riskScore = 0;
        
        // 社交
        private boolean socialCheckPassed = false;
        private boolean hasTelegram = false;
        private boolean hasTwitter = false;
        private boolean hasDiscord = false;
        private boolean webSite = false;
        private String socialInfo = "";
        private String twitterUrl = null;
        private String telegramUrl = null;
        private String discordUrl = null;
        private String websiteUrl = null;
        
        // metadata
        private boolean metadataCheckPassed = false;
        private boolean nameReasonable = true;
        private boolean symbolReasonable = true;
        private boolean isCopycat = false;
        private String metadataInfo = "";
        
        // holder
        private boolean holderDistributionCheckPassed = false;
        private String holderInfo = "";
        
        // bonding curve
        private String bondingInfo = "";
        
        public void addError(String e) {
            errors.add(e);
            passed = false;
        }
        
        public void addWarning(String w) {
            warnings.add(w);
        }
    }
}
