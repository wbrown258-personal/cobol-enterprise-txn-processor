package com.enterprise.txnprocessor.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public final class BatchDtos {

    private BatchDtos() {}

    public record CreateBatchResponse(String batchRunId, String status) {}

    public record AccountSubmission(
            @NotBlank String accountNum,
            @NotBlank String accountName,
            @NotBlank String accountType,
            @NotBlank String tier,
            @NotBlank String status,
            @NotBlank String currency,
            @NotNull BigDecimal openingBalance,
            BigDecimal dailyXfrLimit,
            BigDecimal overdraftLimit,
            BigDecimal riskWeight,
            String sectorCode,
            String openDate,
            String branchCode
    ) {}

    public record TransactionSubmission(
            long sequenceNum,
            @NotBlank String date,
            @NotBlank String time,
            @NotBlank String type,
            @NotBlank String sourceAccount,
            String targetAccount,
            @NotNull BigDecimal amount,
            @NotBlank String currency,
            String description,
            String operatorId,
            String branchCode,
            String reasonCode,
            int batchId
    ) {}

    public record ImportFilesRequest(String accountsFile, String transactionsFile) {}

    public record ImportFilesResponse(String batchRunId, int accountsImported, int transactionsImported) {}
}
