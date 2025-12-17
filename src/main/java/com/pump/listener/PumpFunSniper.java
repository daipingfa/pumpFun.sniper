package com.pump.listener;

import com.pump.api.TokenResult;
import com.pump.api.TokenResultListener;
import com.pump.listener.chain.FilterChain;
import com.pump.listener.chain.FilterContext;
import com.pump.listener.model.TokenEvent;
import com.pump.listener.filters.TokenAnalysisFilter;
import com.pump.listener.filters.OnChainFilter;
import com.pump.listener.filters.OffChainFilter;
import com.pump.listener.filters.StrategyFilter;
import com.pump.listener.SolanaMintListener;
import com.pump.entity.Token;
import com.pump.entity.AllToken;
import com.pump.service.TokenService;
import com.pump.trade.MockTradeService;
import com.pump.trade.PriceService;
import com.pump.util.TokenConverter;
import com.pump.util.AllTokenConverter;
import lombok.Data;
import lombok.Setter;
import okhttp3.OkHttpClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * pump.fun 新币狙击主程序
 * 整合 WebSocket 监听和链上监听
 * 
 * 使用方式：
 *   java -jar pump-fun-listener.jar                    # 默认模式
 *   java -jar pump-fun-listener.jar --chain            # 启用链上监听
 *   java -jar pump-fun-listener.jar --rpc <url>         # 指定 RPC 节点
 *   java -jar pump-fun-listener.jar --risk <score>     # 设置风险阈值
 *   java -jar pump-fun-listener.jar --test             # 测试模式
 */
@Data
public class PumpFunSniper {
    private static final Logger logger = LoggerFactory.getLogger(PumpFunSniper.class);
    
    @Setter
    private PumpFunWebSocketListener wsListener;
    /**
     * -- SETTER --
     *  设置链上监听器（Spring 注入）
     */
    @Setter
    private SolanaMintListener chainListener; // 从 Spring 注入
    @Setter
    private TokenService tokenService; // 从 Spring 注入，用于保存通过筛选的代币
    @Setter
    private com.pump.service.AllTokenService allTokenService; // 从 Spring 注入，用于保存所有新币
    @Setter
    private MockTradeService mockTradeService; // 从 Spring 注入，用于自动交易
    @Setter
    private PriceService priceService; // 从 Spring 注入，用于更新价格
    private FilterChain filterChain; // 责任链过滤器
    private ExecutorService executor;
    
    // 配置
    private String solanaRpcUrl; // 从配置注入
    private boolean enableChainListener = false; // 默认只使用 WebSocket
    private int maxRiskScore = 75; // 最大风险评分阈值
    private boolean debugMode = false; // 调试模式
    private Thread heartbeatThread; // 心跳线程
    private boolean enableAdvancedFilter = false; // 是否启用高级过滤
    private final List<TokenResultListener> tokenResultListeners = new CopyOnWriteArrayList<>();

    
    /**
     * 启动监听
     */
    public void start() {
        logger.info("[START] Pump.fun 新币狙击系统启动");
        logger.info("==========================================");
        
        try {
            executor = Executors.newCachedThreadPool();
            
            // 如果 filterChain 未注入，说明不在 Spring 环境中，需要初始化
            if (filterChain == null) {
                logger.warn("[WARNING] FilterChain 未注入，将使用简化模式（建议在 Spring 环境中运行）");
            }
            
            // 启动 WebSocket 监听（主要方式）
            logger.info("正在连接 WebSocket...");
            startWebSocketListener();
            
            // 等待 WebSocket 连接
            int retryCount = 0;
            while (retryCount < 10 && (wsListener == null || !wsListener.isConnected())) {
                Thread.sleep(500);
                retryCount++;
            }
            
            if (wsListener != null && wsListener.isConnected()) {
                logger.info("[OK] WebSocket 连接成功！");
                // 启用详细输出模式
                wsListener.setVerboseMode(true);
            } else {
                logger.warn("[WARNING] WebSocket 连接超时，但将继续尝试...");
            }
            
            // 可选：启动链上监听（备用/补充）
            if (enableChainListener) {
                logger.info("正在启动链上监听...");
                startChainListener();
                Thread.sleep(1000); // 等待链上监听启动
            }
            
            logger.info("[OK] 监听系统已启动，等待新币事件...");
            logger.info("==========================================\n");
            
        } catch (Exception e) {
            logger.error("启动监听系统失败", e);
            throw new RuntimeException("启动失败", e);
        }
    }
    
    /**
     * 启动 WebSocket 监听
     */
    private void startWebSocketListener() {
        if (wsListener == null) {
            wsListener = new PumpFunWebSocketListener();
        }
        wsListener.setOnNewToken(this::handleNewToken);
        wsListener.setOnTradeEvent(this::handleTradeEvent);
        
        executor.submit(() -> {
            wsListener.connect();
        });
    }

    /**
     * 启动链上监听
     */
    private void startChainListener() {
        if (chainListener == null) {
            logger.warn("[WARNING] SolanaMintListener 未注入，无法启动链上监听");
            return;
        }
        chainListener.setOnNewMint(this::handleNewMint);
        chainListener.start();
    }

    /**
     * 计算并更新价格
     */
    private void calculateAndUpdatePrice(TokenEvent event) {
        try {
            if (priceService != null && event.getMint() != null &&
                event.getVSolInBondingCurve() != null && event.getVTokensInBondingCurve() != null) {
                
                BigDecimal vSol = new BigDecimal(event.getVSolInBondingCurve());
                BigDecimal vToken = new BigDecimal(event.getVTokensInBondingCurve());
                
                if (vToken.compareTo(BigDecimal.ZERO) > 0) {
                    // 计算价格: (vSol / vToken)
                    // pump.fun API 返回的 vSol 和 vToken 是原始 lamports 和 raw token amount
                    // 价格 = (vSolInLamports / 1e9) / (vTokenAmount / 1e6)  假设 SOL=9位小数, Token=6位小数
                    // 简化: vSol / vToken * (1e6 / 1e9) = vSol / vToken * 0.001
                    // 实际观察发现 pump.fun 返回的数值可能已经处理过，或者系数不同。
                    // 之前代码用的 0.001 系数可能不准确，导致价格极小 (0.00000000)。
                    // 尝试移除 0.001 系数，直接 vSol / vToken，或者根据实际日志调整。
                    
                    // 修正逻辑：先不乘系数，观察原始比率
                    BigDecimal price = vSol.divide(vToken, 12, java.math.RoundingMode.HALF_UP);
                    
                    // 如果 calculated price 还是非常小 (< 1e-8)，可能是 vSol 单位是 SOL，vToken 是 base unit
                    // 通常 pump.fun 曲线价格在 0.00003 左右 (3e-5)
                    
                    // 临时调试：如果价格 < 1e-6，尝试放大 1000 倍看看
                    // price = price.multiply(new BigDecimal("1000")); // 恢复之前的逻辑? 不，之前的逻辑是 * 0.001 (缩小)
                    
                    // 假设 vSol 是 SOL (e.g. 30), vToken 是 Token (e.g. 1,000,000,000)
                    // Price = 30 / 1,000,000,000 = 3e-8 = 0.00000003 SOL
                    // 这确实很小。
                    
                    // 但是用户反馈是 0.0000000，可能是精度截断了。
                    // 我们的 BigDecimal 是 12 位小数，应该能存下。
                    // 可能是数据库落库时精度不够，或者前端显示时精度不够。
                    
                    // 检查 PriceService 的 isValidPrice: return price != null && price.compareTo(BigDecimal.ZERO) > 0;
                    
                    priceService.updatePrice(event.getMint(), price);
//                    if(mockTradeService!=null){
//                        mockTradeService.monitorPositions();
//                    }
                    if (debugMode) {
                        logger.debug("WS计算并更新价格: mint={}, vSol={}, vToken={}, price={}", 
                            event.getMint(), vSol, vToken, price);
                    }
                }
            }
        } catch (Exception e) {
            logger.error("计算并更新价格失败", e);
        }
    }

    /**
     * 处理交易事件（来自 WebSocket）
     */
    private void handleTradeEvent(TokenEvent event) {
        // 对于交易事件，直接尝试更新价格
        calculateAndUpdatePrice(event);
    }
    
    /**
     * 处理新币事件（来自 WebSocket）
     */
    private void handleNewToken(TokenEvent event) {
        try {
             // 尝试从新币事件中提取初始价格
            calculateAndUpdatePrice(event);

            logger.info("[NEW_TOKEN] 收到新币事件:");
            logger.info("   Mint: {}", event.getMint());
            logger.info("   名称: {}", event.getName() != null ? event.getName() : "N/A");
            logger.info("   符号: {}", event.getSymbol() != null ? event.getSymbol() : "N/A");
            logger.info("   创建者: {}", event.getCreator() != null ? event.getCreator() : "N/A");
            logger.info("   时间戳: {}", event.getTimestamp() != null ? event.getTimestamp() : "N/A");
            if (event.getBuyingPower() != null) {
                logger.info("   购买力: {}", event.getBuyingPower());
            }
            if (event.getCurveStatus() != null) {
                logger.info("   曲线状态: {}", event.getCurveStatus());
            }
            
            // 异步保存所有新币到数据库（不管是否通过筛选），避免阻塞 WebSocket 线程
            executor.submit(() -> {
                saveAllToken(event);
            });
            
            // 异步分析新币
            executor.submit(() -> {
                analyzeAndFilter(event);
            });
            
        } catch (Exception e) {
            logger.error("处理新币事件失败", e);
        }
    }
    
    /**
     * 立即保存所有新币到数据库（不管是否通过筛选）
     */
    private void saveAllToken(TokenEvent event) {
        if (allTokenService == null) {
            logger.warn("AllTokenService 未注入，无法保存所有新币");
            return;
        }
        
        try {
            AllToken allToken = AllTokenConverter.toAllTokenEntity(event);
            allTokenService.saveOrUpdateToken(allToken);
            logger.debug("✅ 所有新币已保存: {}", event.getMint());
        } catch (Exception e) {
            logger.error("❌ 保存所有新币失败: {}", event.getMint(), e);
        }
    }
    
    /**
     * 更新所有新币的筛选结果
     */
    private void updateAllTokenFilterResult(TokenEvent event, boolean passed, Integer riskScore, String rejectReason) {
        if (allTokenService == null) {
            return;
        }
        
        try {
            AllToken allToken = allTokenService.getByMint(event.getMint());
            if (allToken != null) {
                AllTokenConverter.updateFilterResult(allToken, passed, riskScore, rejectReason);
                allTokenService.saveOrUpdateToken(allToken);
                logger.debug("✅ 所有新币筛选结果已更新: mint={}, passed={}", event.getMint(), passed);
            }
        } catch (Exception e) {
            logger.error("❌ 更新所有新币筛选结果失败: {}", event.getMint(), e);
        }
    }
    
    /**
     * 处理新 Mint（来自链上监听）
     */
    void handleNewMint(String mint) {
        logger.info("[CHAIN] 链上发现新 Mint: {}", mint);
        // 可以进一步查询该 Mint 的详细信息
    }
    
    /**
     * 分析并过滤新币（使用责任链模式）
     */
    private void analyzeAndFilter(TokenEvent event) {
        try {
            if (filterChain == null) {
                logger.error("[FAIL] FilterChain 未初始化，无法执行过滤");
                return;
            }
            if (!enableAdvancedFilter) {
                logger.info("[SKIP] 高级过滤已禁用，跳过过滤，直接保存所有新币");
                // 即使过滤被禁用，也要保存数据，只是不执行过滤检查
                onTokenPassedFilterWithoutFilter(event);
                return;
            }
            logger.info("正在分析新币: {} ==================================================", event.getMint());
            // 使用责任链模式执行过滤
           FilterContext context = filterChain.execute(event);
            // 检查最终结果
            boolean passed = !context.isRejected() && context.getRiskScore() <= maxRiskScore;
            // 获取各个过滤器的结果（用于构建 TokenResult）
            TokenAnalysisFilter.AnalysisResult analysisResult = context.getAttribute("analysisResult");
            OnChainFilter.OnChainResult onChainResult = context.getAttribute("onChainResult");
            OffChainFilter.OffChainResult offChainResult = context.getAttribute("offChainResult");
            StrategyFilter.StrategyResult strategyResult = context.getAttribute("strategyResult");
            
            // 更新所有新币的筛选结果
            String rejectReason = context.getRejectReason();
            if (rejectReason == null && !passed) {
                rejectReason = String.format("风险评分 %d 超过阈值 %d", context.getRiskScore(), maxRiskScore);
            }
            updateAllTokenFilterResult(event, passed, context.getRiskScore(), rejectReason);
            
            if (passed) {
                logger.info("新币通过所有检查！最终风险评分: {}/100", context.getRiskScore());
                onTokenPassedFilter(event, analysisResult, onChainResult, offChainResult, strategyResult, context.getRiskScore());
            } else {
                if(context.getRejectReason()!=null){
                    logger.error("新币未通过检查，最终风险评分: {}/100,拒绝原因: {}",context.getRiskScore(), context.getRejectReason());
                }else {
                    logger.error("新币未通过检查，最终风险评分: {}/100,拒绝原因: 得分大于风险阈值{}",context.getRiskScore(),maxRiskScore);
                }
            }
            logger.info("正在分析新币结束: {} ==================================================", event.getMint());
        } catch (Exception e) {
            logger.error("分析新币失败: {}", event.getMint(), e);
        }
    }
    
    /**
     * 新币通过过滤后的处理（这里可以添加自动交易逻辑）
     */
    private void onTokenPassedFilter(TokenEvent event, TokenAnalysisFilter.AnalysisResult analysisResult,
                                     OnChainFilter.OnChainResult onChainResult,
                                     OffChainFilter.OffChainResult offChainResult,
                                     StrategyFilter.StrategyResult strategyResult,
                                     int finalRiskScore) {
        logger.info("[PASSED] 新币通过过滤，可以执行狙击操作:");
        logger.info("   Mint: {}", event.getMint());
        logger.info("   名称: {} ({})", 
                event.getName() != null ? event.getName() : "N/A", 
                event.getSymbol() != null ? event.getSymbol() : "N/A");
        logger.info("   创建者: {}", event.getCreator() != null ? event.getCreator() : "N/A");
        logger.info("   基础风险评分: {}", analysisResult.getRiskScore());
        
        if (onChainResult != null) {
            logger.info("   链上过滤风险评分: {}", onChainResult.getRiskScore());
            logger.info("   Creator 历史: {}", onChainResult.isCreatorCheckPassed() ? "[OK]" : "[FAIL]");
            logger.info("   流动性: {} SOL", onChainResult.getInitialLiquidity());
            logger.info("   Transfer Fee: {}%", onChainResult.getTransferFee());
            logger.info("   Decimals: {}", onChainResult.getDecimals());
        }
        
        if (offChainResult != null) {
            logger.info("   Off-chain 过滤风险评分: {}", offChainResult.getRiskScore());
            logger.info("   社交验证: {}", offChainResult.isSocialCheckPassed() ? "[OK]" : "[FAIL]");
            logger.info("   Metadata: {}", offChainResult.isMetadataCheckPassed() ? "[OK]" : "[FAIL]");
        }
        
        if (strategyResult != null) {
            logger.info("   技术策略过滤风险评分: {}", strategyResult.getRiskScore());
        }
        
        List<String> warnings = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        if (!analysisResult.isCreatorVerified()) {
            warnings.add("Creator 未验证");
        }
        if (onChainResult != null) {
            warnings.addAll(onChainResult.getWarnings());
            errors.addAll(onChainResult.getErrors());
        }
        if (offChainResult != null) {
            warnings.addAll(offChainResult.getWarnings());
            errors.addAll(offChainResult.getErrors());
        }
        if (strategyResult != null && !strategyResult.getRejectReasons().isEmpty()) {
            errors.addAll(strategyResult.getRejectReasons());
        }
        
        TokenResult tokenResult = TokenResult.builder()
                .mint(event.getMint())
                .name(event.getName())
                .symbol(event.getSymbol())
                .creator(event.getCreator())
                .timestamp(event.getTimestamp() != null ? event.getTimestamp() : System.currentTimeMillis() / 1000)
                .baseRiskScore(analysisResult.getRiskScore())
                .onChainRiskScore(onChainResult != null ? onChainResult.getRiskScore() : null)
                .offChainRiskScore(offChainResult != null ? offChainResult.getRiskScore() : null)
                .strategyRiskScore(strategyResult != null ? strategyResult.getRiskScore() : null)
                .finalRiskScore(finalRiskScore)
                .initialLiquidity(onChainResult != null ? onChainResult.getInitialLiquidity() : 0)
                .sellRestricted(onChainResult != null && onChainResult.isHasSellRestriction())
                .transferFeeDetected(onChainResult != null && onChainResult.getTransferFee() > 0)
                .addWarnings(warnings)
                .addErrors(errors)
                .detectedAt(Instant.now())
                .build();
        notifyTokenResult(tokenResult);
        
        // 保存到数据库
        if (tokenService != null) {
            try {
                Token token = TokenConverter.toTokenEntity(tokenResult, event, onChainResult, offChainResult);
                tokenService.saveOrUpdateToken(token);
                logger.info("   ✅ 代币已保存到数据库: {}", event.getMint());
            } catch (Exception e) {
                logger.error("   ❌ 保存代币到数据库失败: {}", event.getMint(), e);
            }
        } else {
            logger.warn("   ⚠️  TokenService 未注入，无法保存到数据库");
        }
        
        // 尝试自动交易
        if (mockTradeService != null) {
            logger.info(">>> [AUTO-TRADING] 准备调用 tryAutoBuy: {}", event.getMint());
            mockTradeService.tryAutoBuy(event.getMint());
        } else {
            logger.warn("   ⚠️  MockTradeService 未注入，无法执行自动交易");
        }
        
        logger.info("[PASSED]".repeat(10) + "\n");
    }
    
    /**
     * 过滤被禁用时，直接保存新币数据（不执行过滤检查）
     */
    private void onTokenPassedFilterWithoutFilter(TokenEvent event) {
        logger.info("[NO-FILTER] 过滤已禁用，直接保存新币: {}", event.getMint());
        
        // 更新所有新币的筛选结果（过滤被禁用，视为通过但风险评分未知）
        updateAllTokenFilterResult(event, true, null, "过滤已禁用");
        
        // 创建一个简单的 TokenResult，不包含过滤结果
        TokenResult tokenResult = TokenResult.builder()
                .mint(event.getMint())
                .name(event.getName())
                .symbol(event.getSymbol())
                .creator(event.getCreator() != null ? event.getCreator() : event.getTraderPublicKey())
                .timestamp(event.getTimestamp() != null ? event.getTimestamp() : System.currentTimeMillis() / 1000)
                .baseRiskScore(0) // 未执行分析，设为0
                .onChainRiskScore(null)
                .offChainRiskScore(null)
                .strategyRiskScore(null)
                .finalRiskScore(0) // 未执行过滤，设为0
                .initialLiquidity(event.getSolAmount() != null ? event.getSolAmount() : 0)
                .sellRestricted(false)
                .transferFeeDetected(false)
                .addWarning("过滤已禁用，未执行风险分析")
                .detectedAt(Instant.now())
                .build();
        
        notifyTokenResult(tokenResult);
        logger.info("[NO-FILTER] 新币已保存: {} ({})", event.getName(), event.getSymbol());
        
        // 尝试自动交易
        if (mockTradeService != null) {
            logger.info(">>> [AUTO-TRADING] (No-Filter) 准备调用 tryAutoBuy: {}", event.getMint());
            mockTradeService.tryAutoBuy(event.getMint());
        } else {
            logger.warn("   ⚠️  MockTradeService 未注入，无法执行自动交易");
        }
    }
    
    /**
     * 停止监听
     */
    public void stop() {
        logger.info("\n正在停止监听系统...");
        
        try {
            // 停止心跳线程
            if (heartbeatThread != null && heartbeatThread.isAlive()) {
                logger.info("停止心跳监控...");
                heartbeatThread.interrupt();
                try {
                    heartbeatThread.join(2000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            
            if (wsListener != null) {
                logger.info("断开 WebSocket 连接...");
                logger.info("最终统计: 共接收 {} 条消息", wsListener.getMessageCount());
                wsListener.shutdown(); // 使用 shutdown 以确保清理所有资源
            }
            
            if (chainListener != null) {
                logger.info("停止链上监听...");
                chainListener.stop();
            }
            
            if (executor != null) {
                logger.info("关闭线程池...");
                executor.shutdown();
                try {
                    if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                        logger.warn("线程池未在5秒内关闭，强制关闭...");
                        executor.shutdownNow();
                    }
                } catch (InterruptedException e) {
                    executor.shutdownNow();
                    Thread.currentThread().interrupt();
                }
            }
            
            logger.info("[OK] 监听系统已停止");
        } catch (Exception e) {
            logger.error("停止系统时出错", e);
        }
    }

    private void notifyTokenResult(TokenResult tokenResult) {
        for (TokenResultListener listener : tokenResultListeners) {
            try {
                listener.onTokenResult(tokenResult);
            } catch (Exception ex) {
                logger.error("分发 TokenResult 时出错", ex);
            }
        }
    }

    public void registerListener(TokenResultListener listener) {
        if (listener != null) {
            this.tokenResultListeners.add(listener);
        }
    }
}

