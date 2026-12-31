package com.enterprise.txnprocessor.service;

import java.util.Map;

/**
 * Result of executing a single pipeline stage, carrying the COBOL-equivalent
 * return code (0=Success, 4=Warning, 8=Error, 12=Severe) and stage metrics.
 */
public record StepResult(
        String programId,
        String stepName,
        int returnCode,
        Map<String, Object> metrics,
        String reportContent
) {
    public StepResult(String programId, String stepName, int returnCode, Map<String, Object> metrics) {
        this(programId, stepName, returnCode, metrics, null);
    }
}
