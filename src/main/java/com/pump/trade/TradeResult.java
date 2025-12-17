package com.pump.trade;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 交易结果
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TradeResult {
    private boolean success;
    private String orderId; // 订单ID
    private String tokenMint; // 代币合约地址
    private TradeType tradeType; // 交易类型：买入/卖出
    private BigDecimal amount; // 交易数量
    private BigDecimal price; // 成交价格
    private BigDecimal totalCost; // 总成本（买入）或总收益（卖出）
    private BigDecimal fee; // 手续费
    private LocalDateTime timestamp; // 交易时间
    private String errorMessage; // 错误信息
    private BigDecimal balanceAfter; // 交易后余额
}


