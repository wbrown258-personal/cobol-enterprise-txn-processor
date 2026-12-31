package com.enterprise.txnprocessor.repository;

import com.enterprise.txnprocessor.entity.LedgerAccountEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LedgerAccountRepository extends JpaRepository<LedgerAccountEntity, Long> {
    List<LedgerAccountEntity> findByBatchRunIdOrderByLineOrderAsc(String batchRunId);
    Optional<LedgerAccountEntity> findByBatchRunIdAndAccountNum(String batchRunId, String accountNum);
}
