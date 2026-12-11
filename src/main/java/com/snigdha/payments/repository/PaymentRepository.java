package com.snigdha.payments.repository;

import com.snigdha.payments.domain.Payment;
import com.snigdha.payments.domain.PaymentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByReference(String reference);

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    Page<Payment> findByStatus(PaymentStatus status, Pageable pageable);

    // Fraud features
    List<Payment> findTop20ByDebtorAccountOrderByCreatedAtDesc(String debtorAccount);

    boolean existsByDebtorAccountAndCreditorAccount(String debtorAccount, String creditorAccount);

    long countByDebtorAccountAndCreatedAtAfter(String debtorAccount, Instant since);

    // Reconciliation: payments that reached a status within a time window
    List<Payment> findByStatusAndUpdatedAtGreaterThanEqualAndUpdatedAtLessThan(
            PaymentStatus status, Instant from, Instant to);
}
