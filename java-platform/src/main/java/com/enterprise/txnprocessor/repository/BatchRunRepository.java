package com.enterprise.txnprocessor.repository;

import com.enterprise.txnprocessor.entity.BatchRunEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BatchRunRepository extends JpaRepository<BatchRunEntity, String> {
    List<BatchRunEntity> findAllByOrderByCreatedAtDesc();
}
