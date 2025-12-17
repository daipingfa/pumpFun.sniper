package com.pump.api;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Aggregated token result that will be exposed via REST API and UI.
 */
public class TokenResult {
    private String mint;
    private String name;
    private String symbol;
    private String creator;
    private long timestamp;
    private int baseRiskScore;
    private Integer onChainRiskScore;
    private Integer offChainRiskScore;
    private Integer strategyRiskScore;
    private int finalRiskScore;
    private double initialLiquidity;
    private boolean sellRestricted;
    private boolean transferFeeDetected;
    private List<String> warnings = new ArrayList<>();
    private List<String> errors = new ArrayList<>();
    private Instant detectedAt;

    public TokenResult() {
    }

    private TokenResult(Builder builder) {
        this.mint = builder.mint;
        this.name = builder.name;
        this.symbol = builder.symbol;
        this.creator = builder.creator;
        this.timestamp = builder.timestamp;
        this.baseRiskScore = builder.baseRiskScore;
        this.onChainRiskScore = builder.onChainRiskScore;
        this.offChainRiskScore = builder.offChainRiskScore;
        this.strategyRiskScore = builder.strategyRiskScore;
        this.finalRiskScore = builder.finalRiskScore;
        this.initialLiquidity = builder.initialLiquidity;
        this.sellRestricted = builder.sellRestricted;
        this.transferFeeDetected = builder.transferFeeDetected;
        this.warnings = Collections.unmodifiableList(new ArrayList<>(builder.warnings));
        this.errors = Collections.unmodifiableList(new ArrayList<>(builder.errors));
        this.detectedAt = builder.detectedAt;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getMint() {
        return mint;
    }

    public String getName() {
        return name;
    }

    public String getSymbol() {
        return symbol;
    }

    public String getCreator() {
        return creator;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public int getBaseRiskScore() {
        return baseRiskScore;
    }

    public Integer getOnChainRiskScore() {
        return onChainRiskScore;
    }

    public Integer getOffChainRiskScore() {
        return offChainRiskScore;
    }

    public Integer getStrategyRiskScore() {
        return strategyRiskScore;
    }

    public int getFinalRiskScore() {
        return finalRiskScore;
    }

    public double getInitialLiquidity() {
        return initialLiquidity;
    }

    public boolean isSellRestricted() {
        return sellRestricted;
    }

    public boolean isTransferFeeDetected() {
        return transferFeeDetected;
    }

    public List<String> getWarnings() {
        return warnings;
    }

    public List<String> getErrors() {
        return errors;
    }

    public Instant getDetectedAt() {
        return detectedAt;
    }

    public static class Builder {
        private String mint;
        private String name;
        private String symbol;
        private String creator;
        private long timestamp;
        private int baseRiskScore;
        private Integer onChainRiskScore;
        private Integer offChainRiskScore;
        private Integer strategyRiskScore;
        private int finalRiskScore;
        private double initialLiquidity;
        private boolean sellRestricted;
        private boolean transferFeeDetected;
        private final List<String> warnings = new ArrayList<>();
        private final List<String> errors = new ArrayList<>();
        private Instant detectedAt = Instant.now();

        public Builder mint(String mint) {
            this.mint = mint;
            return this;
        }

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder symbol(String symbol) {
            this.symbol = symbol;
            return this;
        }

        public Builder creator(String creator) {
            this.creator = creator;
            return this;
        }

        public Builder timestamp(long timestamp) {
            this.timestamp = timestamp;
            return this;
        }

        public Builder baseRiskScore(int baseRiskScore) {
            this.baseRiskScore = baseRiskScore;
            return this;
        }

        public Builder onChainRiskScore(Integer onChainRiskScore) {
            this.onChainRiskScore = onChainRiskScore;
            return this;
        }

        public Builder offChainRiskScore(Integer offChainRiskScore) {
            this.offChainRiskScore = offChainRiskScore;
            return this;
        }

        public Builder strategyRiskScore(Integer strategyRiskScore) {
            this.strategyRiskScore = strategyRiskScore;
            return this;
        }

        public Builder finalRiskScore(int finalRiskScore) {
            this.finalRiskScore = finalRiskScore;
            return this;
        }

        public Builder initialLiquidity(double initialLiquidity) {
            this.initialLiquidity = initialLiquidity;
            return this;
        }

        public Builder sellRestricted(boolean sellRestricted) {
            this.sellRestricted = sellRestricted;
            return this;
        }

        public Builder transferFeeDetected(boolean transferFeeDetected) {
            this.transferFeeDetected = transferFeeDetected;
            return this;
        }

        public Builder addWarning(String warning) {
            this.warnings.add(warning);
            return this;
        }

        public Builder addWarnings(List<String> warnings) {
            if (warnings != null) {
                this.warnings.addAll(warnings);
            }
            return this;
        }

        public Builder addError(String error) {
            this.errors.add(error);
            return this;
        }

        public Builder addErrors(List<String> errors) {
            if (errors != null) {
                this.errors.addAll(errors);
            }
            return this;
        }

        public Builder detectedAt(Instant detectedAt) {
            this.detectedAt = detectedAt;
            return this;
        }

        public TokenResult build() {
            return new TokenResult(this);
        }
    }
}

