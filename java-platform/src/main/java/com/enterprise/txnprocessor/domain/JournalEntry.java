package com.enterprise.txnprocessor.domain;

import java.math.BigDecimal;

/**
 * Mirrors JRNREC.cpy (150-byte fixed-width double-entry journal record).
 */
public record JournalEntry(
        long entryNum,
        long txnSequence,
        String date,
        String time,
        String debitAccount,
        String creditAccount,
        BigDecimal amount,
        String entryType,
        String description,
        String programId,
        String status
) {}
