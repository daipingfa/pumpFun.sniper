package com.pump.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 所有监听到的新币实体（包括未通过筛选的）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("all_token")
@Schema(description = "所有新币信息")
public class AllToken extends BaseEntity {
    
    @Schema(description = "合约地址 (Mint)", requiredMode = Schema.RequiredMode.REQUIRED)
    @TableField("mint")
    private String mint;
    
    @Schema(description = "代币名称")
    @TableField("name")
    private String name;
    
    @Schema(description = "代币符号")
    @TableField("symbol")
    private String symbol;
    
    @Schema(description = "创建者地址")
    @TableField("creator")
    private String creator;
    
    @Schema(description = "交易签名")
    @TableField("signature")
    private String signature;
    
    @Schema(description = "交易类型", example = "create")
    @TableField("tx_type")
    private String txType;
    
    @Schema(description = "交易者公钥")
    @TableField("trader_public_key")
    private String traderPublicKey;
    
    @Schema(description = "代币精度")
    @TableField("decimals")
    private Integer decimals;
    
    @Schema(description = "初始买入量 (SOL)")
    @TableField("initial_buy")
    private Double initialBuy;
    
    @Schema(description = "SOL 数量")
    @TableField("sol_amount")
    private Double solAmount;
    
    @Schema(description = "Bonding Curve Key")
    @TableField("bonding_curve_key")
    private String bondingCurveKey;
    
    @Schema(description = "Bonding Curve 中的代币数量")
    @TableField("v_tokens_in_bonding_curve")
    private Double vTokensInBondingCurve;
    
    @Schema(description = "Bonding Curve 中的 SOL 数量")
    @TableField("v_sol_in_bonding_curve")
    private Double vSolInBondingCurve;
    
    @Schema(description = "市值 (SOL)")
    @TableField("market_cap_sol")
    private Double marketCapSol;
    
    @Schema(description = "购买力")
    @TableField("buying_power")
    private Double buyingPower;
    
    @Schema(description = "曲线状态")
    @TableField("curve_status")
    private String curveStatus;
    
    @Schema(description = "元数据 URI")
    @TableField("uri")
    private String uri;
    
    @Schema(description = "是否为 Mayhem 模式")
    @TableField("is_mayhem_mode")
    private Boolean isMayhemMode;
    
    @Schema(description = "池类型", example = "pump")
    @TableField("pool")
    private String pool;
    
    @Schema(description = "创建时间戳（秒）")
    @TableField("token_timestamp")
    private Long tokenTimestamp;
    
    @Schema(description = "是否通过筛选", example = "false")
    @TableField("passed_filter")
    private Boolean passedFilter;
    
    @Schema(description = "筛选风险评分")
    @TableField("filter_risk_score")
    private Integer filterRiskScore;
    
    @Schema(description = "筛选拒绝原因")
    @TableField("filter_reject_reason")
    private String filterRejectReason;
}

