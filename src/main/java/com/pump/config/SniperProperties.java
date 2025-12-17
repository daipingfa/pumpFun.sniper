package com.pump.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "sniper")
@Data
public class SniperProperties {
    /**
     * Solana RPC endpoint.
     */
    private String rpcUrl = "https://api.mainnet-beta.solana.com";

    /**
     * Whether to enable Solana chain listener.
     */
    private boolean enableChainListener = false;

    /**
     * Maximum acceptable risk score.
     */
    private int maxRiskScore = 75;

    /**
     * Whether to enable advanced filters.
     */
    private boolean enableAdvancedFilter = true;
}

