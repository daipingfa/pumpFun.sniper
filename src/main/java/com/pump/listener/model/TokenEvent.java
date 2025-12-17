package com.pump.listener.model;

import com.google.gson.annotations.SerializedName;
import lombok.Data;

/**
 * pump.fun 新币事件数据模型
 */
@Data
public class TokenEvent {
    // Getters and Setters

    @SerializedName("type")
    private String type;
    

    @SerializedName("mint")
    private String mint;
    

    @SerializedName("name")
    private String name;

    @SerializedName("symbol")
    private String symbol;
    

    @SerializedName("decimals")
    private Integer decimals;
    

    @SerializedName("creator")
    private String creator;
    

    @SerializedName("timestamp")
    private Long timestamp;
    

    @SerializedName("buying_power")
    private Double buyingPower;
    

    @SerializedName("curve_status")
    private String curveStatus;
    
    @SerializedName("signature")
    private String signature;
    
    @SerializedName("traderPublicKey")
    private String traderPublicKey;
    
    @SerializedName("txType")
    private String txType;
    
    @SerializedName("initialBuy")
    private Double initialBuy;
    
    @SerializedName("solAmount")
    private Double solAmount;
    
    @SerializedName("bondingCurveKey")
    private String bondingCurveKey;
    
    @SerializedName("vTokensInBondingCurve")
    private Double vTokensInBondingCurve;
    
    @SerializedName("vSolInBondingCurve")
    private Double vSolInBondingCurve;
    
    @SerializedName("marketCapSol")
    private Double marketCapSol;
    
    @SerializedName("uri")
    private String uri;
    
    @SerializedName("is_mayhem_mode")
    private Boolean isMayhemMode;
    
    @SerializedName("pool")
    private String pool;
}


