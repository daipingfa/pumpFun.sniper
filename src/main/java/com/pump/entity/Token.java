package com.pump.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 通过过滤的代币实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("token")
@Schema(description = "代币信息")
public class Token extends BaseEntity {
    
    @Schema(description = "合约地址 (Mint)", requiredMode = Schema.RequiredMode.REQUIRED, example = "26rBo8cr4Bpbj7jWovsBWKk856nDZoTE3DgAmyi1pump")
    @TableField("mint")
    private String mint;
    
    @Schema(description = "代币名称", example = "Pump Token")
    @TableField("name")
    private String name;
    
    @Schema(description = "代币符号", example = "PUMP")
    @TableField("symbol")
    private String symbol;
    
    @Schema(description = "创建者地址", example = "3Q6tpvDLSsmZuC154SP4SzCocbi8ahejCqyr8YyXgDJq")
    @TableField("creator")
    private String creator;
    
    @Schema(description = "交易签名", example = "4H6Z6ozT7V91ewXA5Fza6XKXtZqCZo5msguH6eh1zKDBJME8a8R9t3WC72hyZv8znWdqUB5kXQMqZfEivrYEevuK")
    @TableField("signature")
    private String signature;
    
    @Schema(description = "代币精度", example = "6")
    @TableField("decimals")
    private Integer decimals;
    
    @Schema(description = "总供应量", example = "1000000000000000")
    @TableField("total_supply")
    private Long totalSupply;
    
    @Schema(description = "创建时间戳（秒）", example = "1701234567")
    @TableField("token_timestamp")
    private Long tokenTimestamp;
    
    @Schema(description = "初始买入量 (SOL)", example = "1.5")
    @TableField("initial_buy")
    private Double initialBuy;
    
    @Schema(description = "SOL 数量", example = "1.2")
    @TableField("sol_amount")
    private Double solAmount;
    
    @Schema(description = "Bonding Curve Key", example = "6QLwV6QF9XjCKvtX8ocGQtGuQYXrBbT8wTjNN5grvdhX")
    @TableField("bonding_curve_key")
    private String bondingCurveKey;
    
    @Schema(description = "Bonding Curve 中的代币数量", example = "1031730761.884616")
    @TableField("v_tokens_in_bonding_curve")
    private Double vTokensInBondingCurve;
    
    @Schema(description = "Bonding Curve 中的 SOL 数量", example = "31.2")
    @TableField("v_sol_in_bonding_curve")
    private Double vSolInBondingCurve;
    
    @Schema(description = "市值 (SOL)", example = "30.24")
    @TableField("market_cap_sol")
    private Double marketCapSol;
    
    @Schema(description = "元数据 URI", example = "https://ipfs.io/ipfs/...")
    @TableField("uri")
    private String uri;
    
    @Schema(description = "是否为 Mayhem 模式", example = "false")
    @TableField("is_mayhem_mode")
    private Boolean isMayhemMode;
    
    @Schema(description = "池类型", example = "pump")
    @TableField("pool")
    private String pool;
    
    // ========== 过滤结果相关字段 ==========
    
    @Schema(description = "基础风险评分", example = "15")
    @TableField("base_risk_score")
    private Integer baseRiskScore;
    
    @Schema(description = "链上风险评分", example = "20")
    @TableField("on_chain_risk_score")
    private Integer onChainRiskScore;
    
    @Schema(description = "链下风险评分", example = "10")
    @TableField("off_chain_risk_score")
    private Integer offChainRiskScore;
    
    @Schema(description = "策略风险评分", example = "5")
    @TableField("strategy_risk_score")
    private Integer strategyRiskScore;
    
    @Schema(description = "最终风险评分", requiredMode = Schema.RequiredMode.REQUIRED, example = "50")
    @TableField("final_risk_score")
    private Integer finalRiskScore;
    
    @Schema(description = "初始流动性 (SOL)", example = "5.0")
    @TableField("initial_liquidity")
    private Double initialLiquidity;
    
    @Schema(description = "是否有卖出限制", example = "false")
    @TableField("sell_restricted")
    private Boolean sellRestricted;
    
    @Schema(description = "是否检测到转账手续费", example = "false")
    @TableField("transfer_fee_detected")
    private Boolean transferFeeDetected;
    
    @Schema(description = "转账手续费百分比", example = "0.0")
    @TableField("transfer_fee_percent")
    private Double transferFeePercent;
    
    @Schema(description = "Creator 创建的代币数量", example = "5")
    @TableField("creator_tokens_created")
    private Integer creatorTokensCreated;
    
    @Schema(description = "Creator Rug 次数", example = "0")
    @TableField("creator_rug_count")
    private Integer creatorRugCount;
    
    @Schema(description = "是否通过社交检查", example = "true")
    @TableField("social_check_passed")
    private Boolean socialCheckPassed;
    
    @Schema(description = "是否有 Twitter", example = "true")
    @TableField("has_twitter")
    private Boolean hasTwitter;
    
    @Schema(description = "是否有 Telegram", example = "true")
    @TableField("has_telegram")
    private Boolean hasTelegram;
    
    @Schema(description = "是否有 Discord", example = "false")
    @TableField("has_discord")
    private Boolean hasDiscord;
    
    @Schema(description = "是否有网站", example = "true")
    @TableField("has_website")
    private Boolean hasWebsite;
    
    @Schema(description = "Twitter URL", example = "https://twitter.com/username")
    @TableField("twitter_url")
    private String twitterUrl;
    
    @Schema(description = "Telegram URL", example = "https://t.me/username")
    @TableField("telegram_url")
    private String telegramUrl;
    
    @Schema(description = "Discord URL", example = "https://discord.gg/invitecode")
    @TableField("discord_url")
    private String discordUrl;
    
    @Schema(description = "Website URL", example = "https://example.com")
    @TableField("website_url")
    private String websiteUrl;
    
    @Schema(description = "持币分布检查是否通过", example = "true")
    @TableField("holder_distribution_passed")
    private Boolean holderDistributionPassed;
    
    @Schema(description = "Top1 持币比例 (%)", example = "15.5")
    @TableField("holder_top1_percent")
    private Double holderTop1Percent;
    
    @Schema(description = "Top10 持币比例 (%)", example = "45.2")
    @TableField("holder_top10_percent")
    private Double holderTop10Percent;
    
    @Schema(description = "警告信息 (JSON 数组)", example = "[\"流动性较低\", \"市值较小\"]")
    @TableField("warnings")
    private String warnings;
    
    @Schema(description = "错误信息 (JSON 数组)", example = "[]")
    @TableField("errors")
    private String errors;
    
    @Schema(description = "检测到的时间 (ISO 8601)", example = "2024-01-01T12:00:00Z")
    @TableField("detected_at")
    private String detectedAt;
}

