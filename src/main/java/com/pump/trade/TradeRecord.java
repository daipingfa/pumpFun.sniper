package com.pump.trade;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 交易记录
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TradeRecord {
    private String orderId; // 订单ID
    private String tokenMint; // 代币合约地址
    private String tokenSymbol; // 代币符号
    private TradeType tradeType; // 交易类型
    private BigDecimal amount; // 交易数量
    private BigDecimal price; // 成交价格
    private BigDecimal totalCost; // 总成本/收益
    private BigDecimal fee; // 手续费
    private LocalDateTime timestamp; // 交易时间
    private TradePlatform platform; // 交易平台
    private BigDecimal profit; // 交易盈亏 (仅SELL)
    private BigDecimal profitPercent; // 盈亏百分比 (仅SELL)
}

