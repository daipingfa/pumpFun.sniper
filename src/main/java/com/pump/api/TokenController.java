package com.pump.api;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pump.entity.Token;
import com.pump.service.TokenResultService;
import com.pump.service.TokenService;
import com.pump.service.SniperRunner;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 代币 API 控制器
 */
@Tag(name = "代币管理 API", description = "代币相关的 API 接口")
@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
@RequiredArgsConstructor
public class TokenController {

    private final TokenResultService tokenResultService;
    private final TokenService tokenService;
    private final SniperRunner sniperRunner;

    /**
     * 获取实时代币列表（内存中的）
     */
    @Operation(summary = "获取实时代币列表", description = "返回内存中缓存的实时代币列表")
    @GetMapping("/tokens")
    public List<TokenResult> list() {
        return tokenResultService.list();
    }

    /**
     * 获取数据库中存储的代币列表（分页）
     */
    @Operation(summary = "分页查询代币列表", description = "从数据库中分页查询已保存的代币，支持搜索")
    @GetMapping("/tokens/page")
    public ResponseEntity<Map<String, Object>> listTokens(
            @Parameter(description = "当前页码", example = "1") @RequestParam(defaultValue = "1") int current,
            @Parameter(description = "每页大小", example = "10") @RequestParam(defaultValue = "10") int size,
            @Parameter(description = "搜索关键词") @RequestParam(required = false) String keyword,
            @Parameter(description = "搜索类型: mint, name, symbol, creator, all", example = "all") 
            @RequestParam(required = false, defaultValue = "all") String searchType) {
        IPage<Token> page = tokenService.listTokens(current, size, keyword, searchType);
        
        Map<String, Object> result = new HashMap<>();
        result.put("records", page.getRecords());
        result.put("total", page.getTotal());
        result.put("current", page.getCurrent());
        result.put("size", page.getSize());
        result.put("pages", page.getPages());
        
        return ResponseEntity.ok(result);
    }

    /**
     * 搜索代币
     */
    @Operation(summary = "搜索代币", description = "支持按名称、合约地址、符号、创建者搜索")
    @GetMapping("/tokens/search")
    public ResponseEntity<List<Token>> searchTokens(
            @Parameter(description = "搜索关键词", required = true) @RequestParam String keyword) {
        List<Token> tokens = tokenService.searchTokens(keyword);
        return ResponseEntity.ok(tokens);
    }

    /**
     * 根据合约地址获取代币详情
     */
    @Operation(summary = "根据合约地址获取代币详情", description = "通过 mint 地址精确查询代币信息")
    @GetMapping("/tokens/{mint}")
    public ResponseEntity<Token> getTokenByMint(
            @Parameter(description = "合约地址 (Mint)", required = true) @PathVariable String mint) {
        Token token = tokenService.getByMint(mint);
        if (token == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(token);
    }

    /**
     * 获取最近添加的代币
     */
    @Operation(summary = "获取最近添加的代币", description = "获取最近保存的代币列表")
    @GetMapping("/tokens/recent")
    public ResponseEntity<List<Token>> getRecentTokens(
            @Parameter(description = "返回数量", example = "20") @RequestParam(defaultValue = "20") int limit) {
        List<Token> tokens = tokenService.getRecentTokens(limit);
        return ResponseEntity.ok(tokens);
    }

    /**
     * 清空实时代币列表（内存中的）
     */
    @Operation(summary = "清空实时代币列表", description = "清空内存中缓存的实时代币列表")
    @DeleteMapping("/tokens")
    public ResponseEntity<Void> clear() {
        tokenResultService.clear();
        return ResponseEntity.noContent().build();
    }
    
    /**
     * 获取过滤状态
     */
    @Operation(summary = "获取过滤状态", description = "查询当前过滤功能是否启用")
    @GetMapping("/filter/status")
    public ResponseEntity<Map<String, Object>> getFilterStatus() {
        Map<String, Object> response = new HashMap<>();
        response.put("enabled", sniperRunner.isFilterEnabled());
        return ResponseEntity.ok(response);
    }
    
    /**
     * 设置过滤状态
     */
    @Operation(summary = "设置过滤状态", description = "启用或禁用过滤功能")
    @PostMapping("/filter/enable")
    public ResponseEntity<Map<String, Object>> enableFilter(
            @Parameter(description = "是否启用", example = "true") @RequestParam(defaultValue = "true") boolean enabled) {
        sniperRunner.setFilterEnabled(enabled);
        Map<String, Object> response = new HashMap<>();
        response.put("enabled", enabled);
        response.put("message", enabled ? "过滤已启用" : "过滤已禁用");
        return ResponseEntity.ok(response);
    }
}
