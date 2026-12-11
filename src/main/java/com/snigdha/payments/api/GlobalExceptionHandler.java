package com.snigdha.payments.api;

import com.snigdha.payments.service.IdempotencyConflictException;
import com.snigdha.payments.service.InvalidPaymentStateException;
import com.snigdha.payments.service.PaymentNotFoundException;
import com.snigdha.payments.service.PaymentValidationException;
import com.snigdha.payments.service.SegregationOfDutiesException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps domain exceptions to RFC 7807 problem responses. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(PaymentNotFoundException.class)
    public ProblemDetail notFound(PaymentNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, "Payment not found", e.getMessage());
    }

    @ExceptionHandler(PaymentValidationException.class)
    public ProblemDetail invalid(PaymentValidationException e) {
        return problem(HttpStatus.UNPROCESSABLE_ENTITY, "Payment rejected by business rules", e.getMessage());
    }

    @ExceptionHandler({InvalidPaymentStateException.class, IdempotencyConflictException.class})
    public ProblemDetail conflict(RuntimeException e) {
        return problem(HttpStatus.CONFLICT, "Conflict", e.getMessage());
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ProblemDetail concurrentUpdate(ObjectOptimisticLockingFailureException e) {
        return problem(HttpStatus.CONFLICT, "Concurrent update",
                "The payment was changed by someone else. Reload it and try again.");
    }

    @ExceptionHandler(SegregationOfDutiesException.class)
    public ProblemDetail forbidden(SegregationOfDutiesException e) {
        return problem(HttpStatus.FORBIDDEN, "Maker-checker rule", e.getMessage());
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(title);
        return pd;
    }
}
