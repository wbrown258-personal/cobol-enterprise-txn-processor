package com.enterprise.txnprocessor.repository;

import com.enterprise.txnprocessor.entity.TransactionEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransactionRepository extends JpaRepository<TransactionEntity, Long> {
    List<TransactionEntity> findByBatchRunIdOrderByLineOrderAsc(String batchRunId);
    List<TransactionEntity> findByBatchRunIdAndStatusOrderByLineOrderAsc(String batchRunId, String status);
    boolean existsByBatchRunIdAndSequenceNumAndStatus(String batchRunId, long sequenceNum, String status);
    boolean existsByBatchRunIdAndSequenceNumAndSequenceSeenTrue(String batchRunId, long sequenceNum);
    long countByBatchRunId(String batchRunId);
}
