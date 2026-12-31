package com.enterprise.txnprocessor.config;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "pipeline")
public class PipelineProperties {

    private String inputDir = "data/input";
    private String workDir = "data/work";
    private String outputDir = "data/output";
    private boolean exportFiles = true;
    private boolean cobolBand1InterestQuirk = false;
    private AuditProperties audit = new AuditProperties();
    private ThresholdProperties thresholds = new ThresholdProperties();

    public String getInputDir() {
        return inputDir;
    }

    public void setInputDir(String inputDir) {
        this.inputDir = inputDir;
    }

    public String getWorkDir() {
        return workDir;
    }

    public void setWorkDir(String workDir) {
        this.workDir = workDir;
    }

    public String getOutputDir() {
        return outputDir;
    }

    public void setOutputDir(String outputDir) {
        this.outputDir = outputDir;
    }

    public boolean isExportFiles() {
        return exportFiles;
    }

    public void setExportFiles(boolean exportFiles) {
        this.exportFiles = exportFiles;
    }

    public boolean isCobolBand1InterestQuirk() {
        return cobolBand1InterestQuirk;
    }

    public void setCobolBand1InterestQuirk(boolean cobolBand1InterestQuirk) {
        this.cobolBand1InterestQuirk = cobolBand1InterestQuirk;
    }

    public AuditProperties getAudit() {
        return audit;
    }

    public void setAudit(AuditProperties audit) {
        this.audit = audit;
    }

    public ThresholdProperties getThresholds() {
        return thresholds;
    }

    public void setThresholds(ThresholdProperties thresholds) {
        this.thresholds = thresholds;
    }

    public static class AuditProperties {
        private boolean hmacEnabled = false;
        private String hmacSecret = "change-me-in-production";

        public boolean isHmacEnabled() {
            return hmacEnabled;
        }

        public void setHmacEnabled(boolean hmacEnabled) {
            this.hmacEnabled = hmacEnabled;
        }

        public String getHmacSecret() {
            return hmacSecret;
        }

        public void setHmacSecret(String hmacSecret) {
            this.hmacSecret = hmacSecret;
        }
    }

    public static class ThresholdProperties {
        private BigDecimal maxAmount = new BigDecimal("99999999999.99");
        private BigDecimal reconTolerance = new BigDecimal("1.00");
        private int highVolumeTxnCount = 50;
        private BigDecimal balanceSwingPercent = new BigDecimal("200");
        private BigDecimal largeTransactionThreshold = new BigDecimal("10000.00");
        private int largeTransactionMaxEntries = 500;
        private BigDecimal baselMinCar = new BigDecimal("0.08");

        public BigDecimal getMaxAmount() {
            return maxAmount;
        }

        public void setMaxAmount(BigDecimal maxAmount) {
            this.maxAmount = maxAmount;
        }

        public BigDecimal getReconTolerance() {
            return reconTolerance;
        }

        public void setReconTolerance(BigDecimal reconTolerance) {
            this.reconTolerance = reconTolerance;
        }

        public int getHighVolumeTxnCount() {
            return highVolumeTxnCount;
        }

        public void setHighVolumeTxnCount(int highVolumeTxnCount) {
            this.highVolumeTxnCount = highVolumeTxnCount;
        }

        public BigDecimal getBalanceSwingPercent() {
            return balanceSwingPercent;
        }

        public void setBalanceSwingPercent(BigDecimal balanceSwingPercent) {
            this.balanceSwingPercent = balanceSwingPercent;
        }

        public BigDecimal getLargeTransactionThreshold() {
            return largeTransactionThreshold;
        }

        public void setLargeTransactionThreshold(BigDecimal largeTransactionThreshold) {
            this.largeTransactionThreshold = largeTransactionThreshold;
        }

        public int getLargeTransactionMaxEntries() {
            return largeTransactionMaxEntries;
        }

        public void setLargeTransactionMaxEntries(int largeTransactionMaxEntries) {
            this.largeTransactionMaxEntries = largeTransactionMaxEntries;
        }

        public BigDecimal getBaselMinCar() {
            return baselMinCar;
        }

        public void setBaselMinCar(BigDecimal baselMinCar) {
            this.baselMinCar = baselMinCar;
        }
    }
}
