package com.pump.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 交易订单实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("trade_order")
@Schema(description = "交易订单")
public class TradeOrder extends BaseEntity {
    
    @Schema(description = "订单ID", requiredMode = Schema.RequiredMode.REQUIRED)
    @TableField("order_id")
    private String orderId;
    
    @Schema(description = "代币合约地址", requiredMode = Schema.RequiredMode.REQUIRED)
    @TableField("token_mint")
    private String tokenMint;
    
    @Schema(description = "代币符号")
    @TableField("token_symbol")
    private String tokenSymbol;
    
    @Schema(description = "交易类型 (BUY/SELL)", requiredMode = Schema.RequiredMode.REQUIRED)
    @TableField("trade_type")
    private String tradeType;
    
    @Schema(description = "交易数量", requiredMode = Schema.RequiredMode.REQUIRED)
    @TableField("amount")
    private BigDecimal amount;
    
    @Schema(description = "成交价格", requiredMode = Schema.RequiredMode.REQUIRED)
    @TableField("price")
    private BigDecimal price;
    
    @Schema(description = "总成本/收益", requiredMode = Schema.RequiredMode.REQUIRED)
    @TableField("total_cost")
    private BigDecimal totalCost;
    
    @Schema(description = "手续费")
    @TableField("fee")
    private BigDecimal fee;
    
    @Schema(description = "交易平台 (MOCK/OKX/BINANCE)", requiredMode = Schema.RequiredMode.REQUIRED)
    @TableField("platform")
    private String platform;
    
    @Schema(description = "交易后余额")
    @TableField("balance_after")
    private BigDecimal balanceAfter;
    
    @Schema(description = "交易盈亏 (仅SELL)")
    @TableField("profit")
    private BigDecimal profit;
    
    @Schema(description = "盈亏百分比 (仅SELL)")
    @TableField("profit_percent")
    private BigDecimal profitPercent;
    
    @Schema(description = "是否成功", requiredMode = Schema.RequiredMode.REQUIRED)
    @TableField("success")
    private Boolean success;
    
    @Schema(description = "错误信息")
    @TableField("error_message")
    private String errorMessage;

    @Schema(description = "关联的测试批次ID")
    @TableField("batch_id")
    private Long batchId;
}

