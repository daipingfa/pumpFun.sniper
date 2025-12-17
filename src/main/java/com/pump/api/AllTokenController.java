package com.pump.api;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.pump.entity.AllToken;
import com.pump.service.AllTokenService;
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
 * 所有新币 API 控制器
 */
@Tag(name = "所有新币 API", description = "所有监听到的新币管理（包括未通过筛选的）")
@RestController
@RequestMapping("/api/all-tokens")
@CrossOrigin(origins = "*")
@RequiredArgsConstructor
public class AllTokenController {

    private final AllTokenService allTokenService;

    /**
     * 分页查询所有新币列表
     */
    @Operation(summary = "分页查询所有新币列表", description = "从数据库中分页查询所有监听到的新币，支持搜索和筛选")
    @GetMapping("/page")
    public ResponseEntity<Map<String, Object>> listAllTokens(
            @Parameter(description = "当前页码", example = "1") @RequestParam(defaultValue = "1") int current,
            @Parameter(description = "每页大小", example = "10") @RequestParam(defaultValue = "10") int size,
            @Parameter(description = "搜索关键词") @RequestParam(required = false) String keyword,
            @Parameter(description = "搜索类型: mint, name, symbol, creator, all", example = "all") 
            @RequestParam(required = false, defaultValue = "all") String searchType,
            @Parameter(description = "筛选：是否通过筛选 (true/false/null表示全部)") 
            @RequestParam(required = false) Boolean passedFilter) {
        IPage<AllToken> page = allTokenService.listAllTokens(current, size, keyword, searchType, passedFilter);
        
        Map<String, Object> result = new HashMap<>();
        result.put("records", page.getRecords());
        result.put("total", page.getTotal());
        result.put("current", page.getCurrent());
        result.put("size", page.getSize());
        result.put("pages", page.getPages());
        
        return ResponseEntity.ok(result);
    }

    /**
     * 搜索所有新币
     */
    @Operation(summary = "搜索所有新币", description = "支持按名称、合约地址、符号、创建者搜索")
    @GetMapping("/search")
    public ResponseEntity<List<AllToken>> searchAllTokens(
            @Parameter(description = "搜索关键词", required = true) @RequestParam String keyword) {
        List<AllToken> tokens = allTokenService.searchAllTokens(keyword);
        return ResponseEntity.ok(tokens);
    }

    /**
     * 根据合约地址获取新币详情
     */
    @Operation(summary = "根据合约地址获取新币详情", description = "通过 mint 地址精确查询新币信息")
    @GetMapping("/{mint}")
    public ResponseEntity<AllToken> getAllTokenByMint(
            @Parameter(description = "合约地址 (Mint)", required = true) @PathVariable String mint) {
        AllToken token = allTokenService.getByMint(mint);
        if (token == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(token);
    }

    /**
     * 获取最近添加的新币
     */
    @Operation(summary = "获取最近添加的新币", description = "获取最近监听到的新币列表")
    @GetMapping("/recent")
    public ResponseEntity<List<AllToken>> getRecentTokens(
            @Parameter(description = "返回数量", example = "20") @RequestParam(defaultValue = "20") int limit) {
        List<AllToken> tokens = allTokenService.getRecentTokens(limit);
        return ResponseEntity.ok(tokens);
    }

    /**
     * 获取统计信息
     */
    @Operation(summary = "获取统计信息", description = "获取所有新币的统计信息（总数、通过数量等）")
    @GetMapping("/statistics")
    public ResponseEntity<Map<String, Object>> getStatistics() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("total", allTokenService.count());
        stats.put("passed", allTokenService.countPassedTokens());
        stats.put("failed", allTokenService.countFailedTokens());
        return ResponseEntity.ok(stats);
    }
}

