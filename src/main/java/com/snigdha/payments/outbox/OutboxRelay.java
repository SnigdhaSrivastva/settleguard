package com.snigdha.payments.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Polls the outbox and publishes pending rows, oldest first.
 *
 * <p>Delivery is at-least-once: a crash after publishing but before marking the row can
 * resend it, so consumers de-duplicate on (reference, status).</p>
 *
 * <p>Ordering: if a payment's message to one destination fails, its later messages to that
 * destination wait for the next poll, so a consumer never sees SETTLED before AUTHORIZED.</p>
 *
 * <p>This assumes one app instance. With several, each poll would claim rows with
 * {@code SELECT ... FOR UPDATE SKIP LOCKED DATA} (DB2) so two instances never send the same row.</p>
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventRepository repository;
    private final OutboxPublisher publisher;
    private final int maxAttempts;

    public OutboxRelay(OutboxEventRepository repository, OutboxPublisher publisher,
                       @Value("${app.outbox.max-attempts:10}") int maxAttempts) {
        this.repository = repository;
        this.publisher = publisher;
        this.maxAttempts = maxAttempts;
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:2000}")
    public void relay() {
        List<OutboxEvent> pending = repository.findTop100ByPublishedAtIsNullAndAttemptsLessThanOrderByIdAsc(maxAttempts);
        if (pending.isEmpty()) {
            return;
        }
        Set<String> blocked = new HashSet<>();
        int published = 0;
        for (OutboxEvent row : pending) {
            String key = row.getDestination() + ":" + row.getAggregateId();
            if (blocked.contains(key)) {
                continue; // an earlier message for this payment failed; keep order
            }
            if (publisher.publish(row.getId())) {
                published++;
            } else {
                blocked.add(key);
            }
        }
        log.debug("Outbox relay published {} of {} pending messages", published, pending.size());
    }
}
