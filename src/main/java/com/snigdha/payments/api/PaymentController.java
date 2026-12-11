package com.snigdha.payments.api;

import com.snigdha.payments.api.PaymentDtos.CreatePaymentRequest;
import com.snigdha.payments.api.PaymentDtos.PaymentResponse;
import com.snigdha.payments.api.PaymentDtos.RejectPaymentRequest;
import com.snigdha.payments.domain.Payment;
import com.snigdha.payments.domain.PaymentStatus;
import com.snigdha.payments.service.NewPaymentCommand;
import com.snigdha.payments.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.security.Principal;
import java.util.Map;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("hasRole('PAYMENTS_OPERATOR')")
    public ResponseEntity<PaymentResponse> create(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                                  @Valid @RequestBody CreatePaymentRequest request,
                                                  Principal principal) {
        Payment payment = service.initiate(
                new NewPaymentCommand(request.debtorAccount(), request.creditorAccount(),
                        request.amount(), request.currency()),
                idempotencyKey,
                principal.getName());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{reference}").buildAndExpand(payment.getReference()).toUri();
        return ResponseEntity.created(location).body(PaymentResponse.from(payment));
    }

    @GetMapping("/{reference}")
    public PaymentResponse get(@PathVariable String reference) {
        return PaymentResponse.from(service.get(reference));
    }

    @GetMapping
    public Map<String, Object> list(@RequestParam(required = false) PaymentStatus status,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        Page<Payment> result = service.list(status,
                PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "createdAt")));
        return Map.of(
                "content", result.map(PaymentResponse::from).getContent(),
                "page", result.getNumber(),
                "size", result.getSize(),
                "totalElements", result.getTotalElements(),
                "totalPages", result.getTotalPages());
    }

    @PostMapping("/{reference}/authorize")
    @PreAuthorize("hasRole('PAYMENTS_APPROVER')")
    public PaymentResponse authorize(@PathVariable String reference, Principal principal) {
        return PaymentResponse.from(service.authorize(reference, principal.getName()));
    }

    @PostMapping("/{reference}/settle")
    @PreAuthorize("hasRole('PAYMENTS_APPROVER')")
    public PaymentResponse settle(@PathVariable String reference, Principal principal) {
        return PaymentResponse.from(service.settle(reference, principal.getName()));
    }

    @PostMapping("/{reference}/reject")
    @PreAuthorize("hasRole('PAYMENTS_APPROVER')")
    public PaymentResponse reject(@PathVariable String reference,
                                  @Valid @RequestBody(required = false) RejectPaymentRequest request,
                                  Principal principal) {
        String reason = request == null ? null : request.reason();
        return PaymentResponse.from(service.reject(reference, reason, principal.getName()));
    }
}
