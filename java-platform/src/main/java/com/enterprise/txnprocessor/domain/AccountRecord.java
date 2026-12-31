package com.enterprise.txnprocessor.domain;

import java.math.BigDecimal;

/**
 * Mirrors ACTREC.cpy (200-byte fixed-width account master record).
 */
public record AccountRecord(
        String accountNum,
        String accountName,
        String accountType,
        String tier,
        String status,
        String currency,
        BigDecimal openingBalance,
        BigDecimal currentBalance,
        BigDecimal dailyDebitTotal,
        BigDecimal dailyCreditTotal,
        int dailyTxnCount,
        BigDecimal dailyXfrTotal,
        BigDecimal dailyXfrLimit,
        BigDecimal overdraftLimit,
        BigDecimal riskWeight,
        String sectorCode,
        String openDate,
        String lastTxnDate,
        String branchCode
) {}
