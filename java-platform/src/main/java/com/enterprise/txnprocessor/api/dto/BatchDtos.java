package com.enterprise.txnprocessor.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public final class BatchDtos {

    public static final String LATIN1_PRINTABLE = "^[\\u0020-\\u00FF]*$";
    private static final String LATIN1_MSG = "must contain printable ISO-8859-1 characters only";

    private BatchDtos() {}

    public record CreateBatchResponse(String batchRunId, String status) {}

    public record AccountSubmission(
            @NotBlank @Size(max = 12) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String accountNum,
            @NotBlank @Size(max = 30) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String accountName,
            @NotBlank @Size(max = 3) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String accountType,
            @NotBlank @Size(max = 1) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String tier,
            @NotBlank @Size(max = 1) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String status,
            @NotBlank @Size(max = 3) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String currency,
            @NotNull BigDecimal openingBalance,
            BigDecimal dailyXfrLimit,
            BigDecimal overdraftLimit,
            BigDecimal riskWeight,
            @Size(max = 4) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String sectorCode,
            @Size(max = 8) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String openDate,
            @Size(max = 6) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String branchCode
    ) {}

    public record TransactionSubmission(
            long sequenceNum,
            @NotBlank @Size(max = 8) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String date,
            @NotBlank @Size(max = 6) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String time,
            @NotBlank @Size(max = 3) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String type,
            @NotBlank @Size(max = 12) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String sourceAccount,
            @Size(max = 12) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String targetAccount,
            @NotNull BigDecimal amount,
            @NotBlank @Size(max = 3) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String currency,
            @Size(max = 40) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String description,
            @Size(max = 8) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String operatorId,
            @Size(max = 6) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String branchCode,
            @Size(max = 4) @Pattern(regexp = LATIN1_PRINTABLE, message = LATIN1_MSG) String reasonCode,
            int batchId
    ) {}

    public record ImportFilesRequest(String accountsFile, String transactionsFile) {}

    public record ImportFilesResponse(String batchRunId, int accountsImported, int transactionsImported) {}
}
