package com.enterprise.txnprocessor.domain;

import java.math.BigDecimal;

/**
 * Mirrors ERRREC.cpy (180-byte fixed-width error/exception record).
 */
public record ErrorRecord(
        long sequenceNum,
        long txnSequence,
        String date,
        String time,
        String code,
        String severity,
        String programId,
        String description,
        String sourceAccount,
        String targetAccount,
        BigDecimal amount,
        String originalType,
        String reprocessFlag
) {}
