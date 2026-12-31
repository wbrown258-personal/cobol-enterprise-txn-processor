package com.enterprise.txnprocessor.repository;

import com.enterprise.txnprocessor.entity.AccountEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<AccountEntity, Long> {
    List<AccountEntity> findByBatchRunIdOrderByLineOrderAsc(String batchRunId);
    Optional<AccountEntity> findByBatchRunIdAndAccountNum(String batchRunId, String accountNum);
    long countByBatchRunId(String batchRunId);
}
