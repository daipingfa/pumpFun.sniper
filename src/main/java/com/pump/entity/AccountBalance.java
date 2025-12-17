package com.pump.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 账户余额快照（用于K线图）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("account_balance")
@Schema(description = "账户余额快照")
public class AccountBalance extends BaseEntity {
    
    @Schema(description = "余额（SOL）", requiredMode = Schema.RequiredMode.REQUIRED)
    @TableField("balance")
    private BigDecimal balance;
    
    @Schema(description = "持仓市值（SOL）")
    @TableField("position_value")
    private BigDecimal positionValue;
    
    @Schema(description = "总资产（SOL）", requiredMode = Schema.RequiredMode.REQUIRED)
    @TableField("total_assets")
    private BigDecimal totalAssets;
    
    @Schema(description = "盈亏金额（SOL）")
    @TableField("profit_loss")
    private BigDecimal profitLoss;
    
    @Schema(description = "盈亏百分比")
    @TableField("profit_loss_percent")
    private BigDecimal profitLossPercent;
    
    @Schema(description = "快照时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @TableField("snapshot_time")
    private LocalDateTime snapshotTime;
    
    @Schema(description = "交易平台")
    @TableField("platform")
    private String platform;
}

