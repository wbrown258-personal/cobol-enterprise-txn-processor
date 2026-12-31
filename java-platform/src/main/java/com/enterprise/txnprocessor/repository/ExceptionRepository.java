package com.enterprise.txnprocessor.repository;

import com.enterprise.txnprocessor.entity.ExceptionEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExceptionRepository extends JpaRepository<ExceptionEntity, Long> {
    List<ExceptionEntity> findByBatchRunIdOrderByIdAsc(String batchRunId);
}
