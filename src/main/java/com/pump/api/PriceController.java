package com.pump.api;

import com.pump.trade.PriceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/trade/price")
@RequiredArgsConstructor
@Tag(name = "价格接口", description = "获取代币价格")
public class PriceController {

    private final PriceService priceService;

    @GetMapping("")
    @Operation(summary = "获取代币价格")
    public Map<String, Object> getPrice(@RequestParam String tokenMint) {
        BigDecimal price = priceService.getPrice(tokenMint);
        Map<String, Object> result = new HashMap<>();
        result.put("tokenMint", tokenMint);
        result.put("price", price);
        return result;
    }

    @GetMapping("/sol-usd")
    @Operation(summary = "获取SOL的USD价格")
    public Map<String, Object> getSolPrice() {
        BigDecimal price = priceService.getSolPriceInUsdt();
        Map<String, Object> result = new HashMap<>();
        result.put("currency", "USD");
        result.put("price", price);
        return result;
    }
}

