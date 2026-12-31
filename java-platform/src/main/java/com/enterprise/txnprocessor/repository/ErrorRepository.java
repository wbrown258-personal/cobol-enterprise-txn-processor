package com.enterprise.txnprocessor.repository;

import com.enterprise.txnprocessor.entity.ErrorEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ErrorRepository extends JpaRepository<ErrorEntity, Long> {
    List<ErrorEntity> findByBatchRunIdOrderByIdAsc(String batchRunId);
    List<ErrorEntity> findByBatchRunIdAndProgramIdOrderBySequenceNumAsc(String batchRunId, String programId);
}
