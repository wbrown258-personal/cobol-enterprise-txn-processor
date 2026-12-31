package com.enterprise.txnprocessor.service;

import static com.enterprise.txnprocessor.fixedwidth.CobolFormatting.*;

import com.enterprise.txnprocessor.entity.AccountEntity;
import com.enterprise.txnprocessor.entity.AuditEntity;
import com.enterprise.txnprocessor.entity.JournalEntryEntity;
import com.enterprise.txnprocessor.entity.LedgerAccountEntity;
import com.enterprise.txnprocessor.repository.AccountRepository;
import com.enterprise.txnprocessor.repository.AuditRepository;
import com.enterprise.txnprocessor.repository.JournalEntryRepository;
import com.enterprise.txnprocessor.repository.LedgerAccountRepository;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stage 3: General Ledger Posting Engine (replaces LEDGR00.cbl).
 *
 * Posts double-entry journal entries to the general ledger table and verifies
 * the debit == credit invariant. Warning-only on imbalance; always returns RC=0
 * for exact COBOL parity.
 */
@Service
public class LedgerService {

    private static final Logger log = LoggerFactory.getLogger(LedgerService.class);
    public static final String PROGRAM_ID = "LEDGR00 ";
    public static final String STAGE_ID = "LEDGR00";

    private final AccountRepository accountRepository;
    private final JournalEntryRepository journalEntryRepository;
    private final LedgerAccountRepository ledgerAccountRepository;
    private final AuditRepository auditRepository;
    private final AuditHashService auditHashService;

    public LedgerService(
            AccountRepository accountRepository,
            JournalEntryRepository journalEntryRepository,
            LedgerAccountRepository ledgerAccountRepository,
            AuditRepository auditRepository,
            AuditHashService auditHashService
    ) {
        this.accountRepository = accountRepository;
        this.journalEntryRepository = journalEntryRepository;
        this.ledgerAccountRepository = ledgerAccountRepository;
        this.auditRepository = auditRepository;
        this.auditHashService = auditHashService;
    }

    @Transactional
    public StepResult execute(String batchRunId, String runDate, String runTime) {
        List<AccountEntity> accounts = accountRepository.findByBatchRunIdOrderByLineOrderAsc(batchRunId);
        int ledgerOrder = 0;
        for (AccountEntity acct : accounts) {
            ledgerOrder++;
            LedgerAccountEntity la = new LedgerAccountEntity();
            la.setBatchRunId(batchRunId);
            la.setLineOrder(ledgerOrder);
            la.setAccountNum(acct.getAccountNum());
            la.setTotalDebit(BigDecimal.ZERO.setScale(2));
            la.setTotalCredit(BigDecimal.ZERO.setScale(2));
            la.setNetBalance(BigDecimal.ZERO.setScale(2));
            la.setPostingCount(0);
            ledgerAccountRepository.save(la);
        }
        ledgerAccountRepository.flush();

        List<JournalEntryEntity> entries = journalEntryRepository.findByBatchRunIdOrderByEntryNumAsc(batchRunId);
        long postingSeq = 0;
        long auditSeq = 0;
        BigDecimal totalDebits = BigDecimal.ZERO.setScale(2);
        BigDecimal totalCredits = BigDecimal.ZERO.setScale(2);
        String prevHash = AuditHashService.GENESIS_HASH;
        String prevHmac = "";

        for (JournalEntryEntity jrn : entries) {
            LedgerAccountEntity debitAcct = findOrCreateLedgerAccount(batchRunId, jrn.getDebitAccount(), ++ledgerOrder);
            if (debitAcct.getLineOrder() != ledgerOrder) {
                ledgerOrder--;
            }
            LedgerAccountEntity creditAcct = findOrCreateLedgerAccount(batchRunId, jrn.getCreditAccount(), ++ledgerOrder);
            if (creditAcct.getLineOrder() != ledgerOrder) {
                ledgerOrder--;
            }

            debitAcct.setTotalDebit(truncate(debitAcct.getTotalDebit().add(jrn.getAmount()), 2));
            debitAcct.setNetBalance(truncate(debitAcct.getNetBalance().subtract(jrn.getAmount()), 2));
            debitAcct.setPostingCount(debitAcct.getPostingCount() + 1);
            ledgerAccountRepository.save(debitAcct);

            creditAcct.setTotalCredit(truncate(creditAcct.getTotalCredit().add(jrn.getAmount()), 2));
            creditAcct.setNetBalance(truncate(creditAcct.getNetBalance().add(jrn.getAmount()), 2));
            creditAcct.setPostingCount(creditAcct.getPostingCount() + 1);
            ledgerAccountRepository.save(creditAcct);

            totalDebits = truncate(totalDebits.add(jrn.getAmount()), 2);
            totalCredits = truncate(totalCredits.add(jrn.getAmount()), 2);

            postingSeq++;
            jrn.setPostingNum(postingSeq);
            journalEntryRepository.save(jrn);

            auditSeq++;
            AuditEntity aud = new AuditEntity();
            aud.setBatchRunId(batchRunId);
            aud.setStage(STAGE_ID);
            aud.setSequenceNum(auditSeq);
            aud.setDate(runDate);
            aud.setTime(runTime);
            aud.setProgramId(PROGRAM_ID);
            aud.setActionCode("PST");
            aud.setTxnSequence(jrn.getTxnSequence());
            aud.setAccountNum(padRight(jrn.getDebitAccount(), 12));
            aud.setAmount(jrn.getAmount());
            aud.setBeforeBalance(BigDecimal.ZERO.setScale(2));
            aud.setAfterBalance(BigDecimal.ZERO.setScale(2));
            aud.setOperatorId("        ");
            aud.setDescription(padRight("Posted " + jrn.getEntryType() + " entry #"
                    + formatUnsignedLong(jrn.getEntryNum(), 10), 50));
            aud.setPrevHash(prevHash);
            aud.setCurrHash(auditHashService.computeLegacyHash(auditSeq, jrn.getTxnSequence(), prevHash));
            aud.setChainStatus(auditSeq == 1 ? "F" : "V");
            if (auditHashService.isHmacEnabled()) {
                aud.setHmacHash(auditHashService.computeHmacChain(
                        auditSeq, PROGRAM_ID, "PST", jrn.getTxnSequence(),
                        aud.getAccountNum(), jrn.getAmount().toPlainString(), prevHmac));
                prevHmac = aud.getHmacHash();
            }
            prevHash = aud.getCurrHash();
            auditRepository.save(aud);
        }

        BigDecimal imbalance = totalDebits.subtract(totalCredits);
        if (imbalance.compareTo(BigDecimal.ZERO) != 0) {
            log.warn("LEDGR00: Ledger imbalance detected: debits={}, credits={}, imbalance={}",
                    totalDebits, totalCredits, imbalance);
        } else {
            log.info("LEDGR00 complete: entriesPosted={}, totalDebits={}, totalCredits={}, ledgerAccounts={}",
                    postingSeq, totalDebits, totalCredits, ledgerOrder);
        }

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("journalEntriesRead", entries.size());
        metrics.put("entriesPosted", postingSeq);
        metrics.put("ledgerAccounts", ledgerOrder);
        metrics.put("totalDebits", totalDebits);
        metrics.put("totalCredits", totalCredits);
        metrics.put("imbalance", imbalance);
        return new StepResult(STAGE_ID, "General Ledger Posting", 0, metrics);
    }

    private LedgerAccountEntity findOrCreateLedgerAccount(String batchRunId, String accountNum, int candidateOrder) {
        String padded = padRight(accountNum, 12);
        return ledgerAccountRepository.findByBatchRunIdAndAccountNum(batchRunId, padded)
                .orElseGet(() -> {
                    LedgerAccountEntity la = new LedgerAccountEntity();
                    la.setBatchRunId(batchRunId);
                    la.setLineOrder(candidateOrder);
                    la.setAccountNum(padded);
                    la.setTotalDebit(BigDecimal.ZERO.setScale(2));
                    la.setTotalCredit(BigDecimal.ZERO.setScale(2));
                    la.setNetBalance(BigDecimal.ZERO.setScale(2));
                    la.setPostingCount(0);
                    return ledgerAccountRepository.saveAndFlush(la);
                });
    }
}
