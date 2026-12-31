package com.enterprise.txnprocessor.domain;

import java.math.BigDecimal;

/**
 * Mirrors AUDREC.cpy (250-byte fixed-width tamper-evident audit trail record).
 */
public record AuditRecord(
        long sequenceNum,
        String date,
        String time,
        String programId,
        String actionCode,
        long txnSequence,
        String accountNum,
        BigDecimal amount,
        BigDecimal beforeBalance,
        BigDecimal afterBalance,
        String operatorId,
        String description,
        String prevHash,
        String currHash,
        String chainStatus
) {}
