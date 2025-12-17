package com.pump.api;

import com.pump.entity.AccountBalance;
import com.pump.trade.*;
import com.pump.trade.config.TradeConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 交易 API 控制器
 */
@Tag(name = "交易 API", description = "代币买卖交易接口")
@RestController
@RequestMapping("/api/trade")
@CrossOrigin(origins = "*")
@RequiredArgsConstructor
public class TradeController {
    
    private final TradeServiceFactory tradeServiceFactory;
    private final TradeBalanceSnapshotService snapshotService;
    private final TradeConfig tradeConfig;
    private final BalanceService balanceService;
    
    /**
     * 获取自动交易策略配置
     */
    @Operation(summary = "获取策略配置", description = "获取自动交易策略配置")
    @GetMapping("/strategy")
    public ResponseEntity<TradeConfig.StrategyConfig> getStrategyConfig() {
        return ResponseEntity.ok(tradeConfig.getStrategy());
    }
    
    /**
     * 更新自动交易策略配置
     */
    @Operation(summary = "更新策略配置", description = "更新自动交易策略配置")
    @PostMapping("/strategy")
    public ResponseEntity<TradeConfig.StrategyConfig> updateStrategyConfig(
            @RequestBody TradeConfig.StrategyConfig config) {
        TradeConfig.StrategyConfig current = tradeConfig.getStrategy();
        current.setEnabled(config.isEnabled());
        current.setTradeAmount(config.getTradeAmount());
        current.setMinBalance(config.getMinBalance());
        current.setMaxConcurrentTrades(config.getMaxConcurrentTrades());
        current.setTakeProfitPercent(config.getTakeProfitPercent());
        current.setStopLossPercent(config.getStopLossPercent());
        return ResponseEntity.ok(current);
    }
    
    /**
     * 获取当前交易平台
     */
    @Operation(summary = "获取当前交易平台", description = "返回当前使用的交易平台")
    @GetMapping("/platform")
    public ResponseEntity<Map<String, Object>> getCurrentPlatform() {
        TradePlatform platform = tradeServiceFactory.getCurrentPlatform();
        Map<String, Object> result = new HashMap<>();
        result.put("platform", platform.getCode());
        result.put("displayName", platform.getDisplayName());
        result.put("available", tradeServiceFactory.getCurrentService().isAvailable());
        return ResponseEntity.ok(result);
    }
    
    /**
     * 切换交易平台
     */
    @Operation(summary = "切换交易平台", description = "切换到指定的交易平台")
    @PostMapping("/platform/switch")
    public ResponseEntity<Map<String, Object>> switchPlatform(
            @Parameter(description = "平台代码: mock, okx, binance") 
            @RequestParam String platform) {
        TradePlatform targetPlatform = TradePlatform.fromCode(platform);
        boolean success = tradeServiceFactory.switchTo(targetPlatform);
        
        Map<String, Object> result = new HashMap<>();
        result.put("success", success);
        if (success) {
            result.put("platform", targetPlatform.getCode());
            result.put("displayName", targetPlatform.getDisplayName());
        } else {
            result.put("error", "切换失败：平台未实现或不可用");
        }
        return ResponseEntity.ok(result);
    }
    
    /**
     * 买入代币
     */
    @Operation(summary = "买入代币", description = "使用 SOL 买入指定代币")
    @PostMapping("/buy")
    public ResponseEntity<TradeResult> buy(
            @Parameter(description = "代币合约地址", required = true) 
            @RequestParam String tokenMint,
            @Parameter(description = "使用的 SOL 数量", required = true) 
            @RequestParam String solAmount) {
        TradeService tradeService = tradeServiceFactory.getCurrentService();
        TradeResult result = tradeService.buy(tokenMint, new BigDecimal(solAmount)).join();
        return ResponseEntity.ok(result);
    }
    
    /**
     * 卖出代币
     */
    @Operation(summary = "卖出代币", description = "卖出指定数量的代币")
    @PostMapping("/sell")
    public ResponseEntity<TradeResult> sell(
            @Parameter(description = "代币合约地址", required = true) 
            @RequestParam String tokenMint,
            @Parameter(description = "卖出的代币数量（null表示全部卖出）") 
            @RequestParam(required = false) String tokenAmount) {
        TradeService tradeService = tradeServiceFactory.getCurrentService();
        BigDecimal amount = tokenAmount != null ? new BigDecimal(tokenAmount) : null;
        TradeResult result = tradeService.sell(tokenMint, amount).join();
        return ResponseEntity.ok(result);
    }
    
    /**
     * 查询持仓
     */
    @Operation(summary = "查询持仓", description = "查询指定代币的持仓信息")
    @GetMapping("/position")
    public ResponseEntity<Position> getPosition(
            @Parameter(description = "代币合约地址（null表示查询所有）") 
            @RequestParam(required = false) String tokenMint) {
        TradeService tradeService = tradeServiceFactory.getCurrentService();
        if (tokenMint != null) {
            Position position = tradeService.getPosition(tokenMint).join();
            return position != null ? ResponseEntity.ok(position) : ResponseEntity.notFound().build();
        } else {
            List<Position> positions = tradeService.getAllPositions().join();
            return positions.isEmpty() ? ResponseEntity.notFound().build() : ResponseEntity.ok(positions.get(0));
        }
    }
    
    /**
     * 查询所有持仓
     */
    @Operation(summary = "查询所有持仓", description = "查询所有代币的持仓信息")
    @GetMapping("/positions")
    public ResponseEntity<List<Position>> getAllPositions() {
        TradeService tradeService = tradeServiceFactory.getCurrentService();
        List<Position> positions = tradeService.getAllPositions().join();
        return ResponseEntity.ok(positions);
    }
    
    /**
     * 设置账户余额（仅限模拟盘）
     */
    @Operation(summary = "设置账户余额", description = "设置模拟盘账户余额 (SOL)")
    @PostMapping("/balance/set")
    public ResponseEntity<Map<String, Object>> setBalance(
            @Parameter(description = "新的余额", required = true) 
            @RequestParam String amount) {
        
        TradeService currentService = tradeServiceFactory.getCurrentService();
        if (currentService.getPlatform() != TradePlatform.MOCK) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", "仅模拟盘支持设置余额"));
        }
        
        try {
            BigDecimal newBalance = new BigDecimal(amount);
            balanceService.setBalance(newBalance);
            return ResponseEntity.ok(Map.of("success", true, "balance", newBalance));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", "设置余额失败: " + e.getMessage()));
        }
    }
    
    /**
     * 查询余额
     */
    @Operation(summary = "查询余额", description = "查询账户余额（SOL）")
    @GetMapping("/balance")
    public ResponseEntity<Map<String, Object>> getBalance() {
        TradeService tradeService = tradeServiceFactory.getCurrentService();
        BigDecimal balance = tradeService.getBalance().join();
        
        Map<String, Object> result = new HashMap<>();
        result.put("balance", balance);
        result.put("platform", tradeServiceFactory.getCurrentPlatform().getCode());
        return ResponseEntity.ok(result);
    }
    
    /**
     * 查询交易历史
     */
    @Operation(summary = "查询交易历史", description = "查询交易记录")
    @GetMapping("/history")
    public ResponseEntity<List<TradeRecord>> getTradeHistory(
            @Parameter(description = "代币合约地址（null表示查询所有）") 
            @RequestParam(required = false) String tokenMint,
            @Parameter(description = "交易类型 (BUY, SELL)")
            @RequestParam(required = false) String tradeType,
            @Parameter(description = "盈亏筛选 (0:所有, 1:盈利, 2:亏损)")
            @RequestParam(defaultValue = "0") int profitFilter,
            @Parameter(description = "限制数量", example = "50") 
            @RequestParam(defaultValue = "50") int limit) {
        TradeService tradeService = tradeServiceFactory.getCurrentService();
        List<TradeRecord> history = tradeService.getTradeHistory(tokenMint, tradeType, profitFilter, limit).join();
        return ResponseEntity.ok(history);
    }

    /**
     * 清空交易历史（仅限模拟盘）
     */
    @Operation(summary = "清空交易历史", description = "清空模拟盘的交易历史记录")
    @DeleteMapping("/history")
    public ResponseEntity<Map<String, Object>> clearHistory() {
        TradeService currentService = tradeServiceFactory.getCurrentService();
        if (currentService instanceof MockTradeService) {
            ((MockTradeService) currentService).clearHistory().join();
            return ResponseEntity.ok(Map.of("success", true));
        } else {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", "仅模拟盘支持清空历史"));
        }
    }
}
