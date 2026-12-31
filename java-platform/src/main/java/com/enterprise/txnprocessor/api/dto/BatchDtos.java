package com.enterprise.txnprocessor.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public final class BatchDtos {

    private BatchDtos() {}

    public record CreateBatchResponse(String batchRunId, String status) {}

    public record AccountSubmission(
            @NotBlank @Size(max = 12) String accountNum,
            @NotBlank @Size(max = 30) String accountName,
            @NotBlank @Size(max = 3) String accountType,
            @NotBlank @Size(max = 1) String tier,
            @NotBlank @Size(max = 1) String status,
            @NotBlank @Size(max = 3) String currency,
            @NotNull BigDecimal openingBalance,
            BigDecimal dailyXfrLimit,
            BigDecimal overdraftLimit,
            BigDecimal riskWeight,
            @Size(max = 4) String sectorCode,
            @Size(max = 8) String openDate,
            @Size(max = 6) String branchCode
    ) {}

    public record TransactionSubmission(
            long sequenceNum,
            @NotBlank @Size(max = 8) String date,
            @NotBlank @Size(max = 6) String time,
            @NotBlank @Size(max = 3) String type,
            @NotBlank @Size(max = 12) String sourceAccount,
            @Size(max = 12) String targetAccount,
            @NotNull BigDecimal amount,
            @NotBlank @Size(max = 3) String currency,
            @Size(max = 40) String description,
            @Size(max = 8) String operatorId,
            @Size(max = 6) String branchCode,
            @Size(max = 4) String reasonCode,
            int batchId
    ) {}

    public record ImportFilesRequest(String accountsFile, String transactionsFile) {}

    public record ImportFilesResponse(String batchRunId, int accountsImported, int transactionsImported) {}
}
