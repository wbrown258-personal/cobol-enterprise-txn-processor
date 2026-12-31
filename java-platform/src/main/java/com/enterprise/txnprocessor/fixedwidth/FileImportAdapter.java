package com.enterprise.txnprocessor.fixedwidth;

import com.enterprise.txnprocessor.domain.AccountRecord;
import com.enterprise.txnprocessor.domain.TransactionRecord;
import com.enterprise.txnprocessor.entity.AccountEntity;
import com.enterprise.txnprocessor.entity.TransactionEntity;
import com.enterprise.txnprocessor.repository.AccountRepository;
import com.enterprise.txnprocessor.repository.TransactionRepository;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Imports legacy fixed-width accounts.dat and transactions.dat files into the relational store.
 */
@Component
public class FileImportAdapter {

    private static final Logger log = LoggerFactory.getLogger(FileImportAdapter.class);

    private final AccountRecordCodec accountCodec;
    private final TransactionRecordCodec transactionCodec;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;

    public FileImportAdapter(
            AccountRecordCodec accountCodec,
            TransactionRecordCodec transactionCodec,
            AccountRepository accountRepository,
            TransactionRepository transactionRepository
    ) {
        this.accountCodec = accountCodec;
        this.transactionCodec = transactionCodec;
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
    }

    @Transactional(rollbackFor = Exception.class)
    public ImportCounts importBatchFiles(String batchRunId, Path accountsFile, Path transactionsFile) throws IOException {
        int accounts = importAccounts(batchRunId, accountsFile);
        int transactions = importTransactions(batchRunId, transactionsFile);
        return new ImportCounts(accounts, transactions);
    }

    public record ImportCounts(int accountsImported, int transactionsImported) {}

    @Transactional(rollbackFor = Exception.class)
    public int importAccounts(String batchRunId, Path accountsFile) throws IOException {
        List<AccountRecord> records = accountCodec.readFile(accountsFile);
        int order = (int) accountRepository.countByBatchRunId(batchRunId);
        for (AccountRecord r : records) {
            order++;
            accountRepository.save(AccountEntity.fromRecord(batchRunId, order, r));
        }
        log.info("Imported {} accounts from {} into batchRunId={}", records.size(), accountsFile, batchRunId);
        return records.size();
    }

    @Transactional(rollbackFor = Exception.class)
    public int importTransactions(String batchRunId, Path transactionsFile) throws IOException {
        List<TransactionRecord> records = transactionCodec.readFile(transactionsFile);
        int order = (int) transactionRepository.countByBatchRunId(batchRunId);
        for (TransactionRecord r : records) {
            order++;
            transactionRepository.save(TransactionEntity.fromRecord(batchRunId, order, r));
        }
        log.info("Imported {} transactions from {} into batchRunId={}", records.size(), transactionsFile, batchRunId);
        return records.size();
    }
}
