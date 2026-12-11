package com.snigdha.payments.recon;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface ReconResultRepository extends JpaRepository<ReconResult, Long> {

    List<ReconResult> findByRunDateOrderByTypeAscReferenceAsc(LocalDate runDate);

    boolean existsByRunDateAndReference(LocalDate runDate, String reference);

    long countByRunDateAndType(LocalDate runDate, ReconResult.Type type);

    /** Lets a run for the same date be repeated: the old results are replaced, not duplicated. */
    @Modifying
    @Query("delete from ReconResult r where r.runDate = :runDate")
    int deleteByRunDate(@Param("runDate") LocalDate runDate);
}
