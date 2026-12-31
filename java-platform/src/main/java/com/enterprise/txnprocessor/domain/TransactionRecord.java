package com.enterprise.txnprocessor.domain;

import java.math.BigDecimal;

/**
 * Mirrors TXNREC.cpy (200-byte fixed-width transaction record).
 */
public record TransactionRecord(
        long sequenceNum,
        String date,
        String time,
        String type,
        String sourceAccount,
        String targetAccount,
        BigDecimal amount,
        String currency,
        String description,
        String operatorId,
        String branchCode,
        String reasonCode,
        String status,
        String errorCode,
        int batchId,
        String checksum
) {
    public TransactionRecord withStatusAndError(String newStatus, String newErrorCode) {
        return new TransactionRecord(
                sequenceNum, date, time, type, sourceAccount, targetAccount,
                amount, currency, description, operatorId, branchCode, reasonCode,
                newStatus, newErrorCode, batchId, checksum
        );
    }

    public TransactionRecord withAmount(BigDecimal newAmount) {
        return new TransactionRecord(
                sequenceNum, date, time, type, sourceAccount, targetAccount,
                newAmount, currency, description, operatorId, branchCode, reasonCode,
                status, errorCode, batchId, checksum
        );
    }
}
