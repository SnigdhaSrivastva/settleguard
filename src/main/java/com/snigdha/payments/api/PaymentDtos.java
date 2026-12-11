package com.snigdha.payments.api;

import com.snigdha.payments.domain.Payment;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

/** Request and response bodies for the REST API. */
public final class PaymentDtos {

    private PaymentDtos() {
    }

    public record CreatePaymentRequest(
            @NotBlank @Size(max = 34) @Pattern(regexp = "[A-Z0-9]+", message = "must be upper-case letters and digits")
            String debtorAccount,
            @NotBlank @Size(max = 34) @Pattern(regexp = "[A-Z0-9]+", message = "must be upper-case letters and digits")
            String creditorAccount,
            @NotNull @DecimalMin(value = "0.01") @Digits(integer = 15, fraction = 2)
            BigDecimal amount,
            @NotBlank @Pattern(regexp = "[A-Z]{3}", message = "must be an ISO 4217 code such as USD")
            String currency) {
    }

    public record RejectPaymentRequest(@Size(max = 200) String reason) {
    }

    public record PaymentResponse(
            String reference,
            String debtorAccount,
            String creditorAccount,
            BigDecimal amount,
            String currency,
            String status,
            String statusReason,
            Integer riskScore,
            String riskLevel,
            String riskReasons,
            String createdBy,
            Instant createdAt,
            Instant updatedAt) {

        public static PaymentResponse from(Payment p) {
            return new PaymentResponse(
                    p.getReference(),
                    p.getDebtorAccount(),
                    p.getCreditorAccount(),
                    p.getAmount(),
                    p.getCurrency(),
                    p.getStatus().name(),
                    p.getStatusReason(),
                    p.getRiskScore(),
                    p.getRiskLevel() == null ? null : p.getRiskLevel().name(),
                    p.getRiskReasons(),
                    p.getCreatedBy(),
                    p.getCreatedAt(),
                    p.getUpdatedAt());
        }
    }
}
