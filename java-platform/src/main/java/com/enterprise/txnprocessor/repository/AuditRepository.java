package com.enterprise.txnprocessor.repository;

import com.enterprise.txnprocessor.entity.AuditEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditRepository extends JpaRepository<AuditEntity, Long> {
    List<AuditEntity> findByBatchRunIdAndStageOrderBySequenceNumAsc(String batchRunId, String stage);
    List<AuditEntity> findByBatchRunIdOrderByIdAsc(String batchRunId);
}
