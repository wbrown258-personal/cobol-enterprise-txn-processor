package com.enterprise.txnprocessor.repository;

import com.enterprise.txnprocessor.entity.BatchRunEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface BatchRunRepository extends JpaRepository<BatchRunEntity, String> {
    List<BatchRunEntity> findAllByOrderByCreatedAtDesc();

    @Modifying
    @Transactional
    @Query("UPDATE BatchRunEntity b SET b.status = 'RUNNING', b.runDate = :runDate, b.runTime = :runTime, "
            + "b.abortedAtStep = null WHERE b.batchRunId = :batchRunId AND b.status = 'CREATED'")
    int claimForExecution(
            @Param("batchRunId") String batchRunId,
            @Param("runDate") String runDate,
            @Param("runTime") String runTime
    );
}
