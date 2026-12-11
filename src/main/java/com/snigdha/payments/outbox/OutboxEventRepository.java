package com.snigdha.payments.outbox;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    /** Oldest unpublished messages first, so each payment's events go out in order. */
    List<OutboxEvent> findTop100ByPublishedAtIsNullAndAttemptsLessThanOrderByIdAsc(int maxAttempts);

    long countByPublishedAtIsNull();
}
