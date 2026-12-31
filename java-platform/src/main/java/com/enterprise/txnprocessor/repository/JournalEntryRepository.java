package com.enterprise.txnprocessor.repository;

import com.enterprise.txnprocessor.entity.JournalEntryEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JournalEntryRepository extends JpaRepository<JournalEntryEntity, Long> {
    List<JournalEntryEntity> findByBatchRunIdOrderByEntryNumAsc(String batchRunId);
    List<JournalEntryEntity> findByBatchRunIdAndPostingNumIsNotNullOrderByPostingNumAsc(String batchRunId);
}
