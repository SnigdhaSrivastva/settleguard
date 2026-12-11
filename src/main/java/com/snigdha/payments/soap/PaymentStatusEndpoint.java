package com.snigdha.payments.soap;

import com.snigdha.payments.domain.Payment;
import com.snigdha.payments.service.PaymentNotFoundException;
import com.snigdha.payments.service.PaymentService;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;
import org.springframework.ws.soap.server.endpoint.annotation.FaultCode;
import org.springframework.ws.soap.server.endpoint.annotation.SoapFault;

/**
 * SOAP endpoint for partners and legacy systems. It reuses the same {@link PaymentService}
 * as the REST API, so both channels always return the same answer.
 */
@Endpoint
public class PaymentStatusEndpoint {

    public static final String NAMESPACE = "http://snigdha.com/payments/soap";

    private final PaymentService service;

    public PaymentStatusEndpoint(PaymentService service) {
        this.service = service;
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "GetPaymentStatusRequest")
    @ResponsePayload
    public GetPaymentStatusResponse getPaymentStatus(@RequestPayload GetPaymentStatusRequest request) {
        Payment p;
        try {
            p = service.get(request.getReference());
        } catch (PaymentNotFoundException e) {
            throw new PaymentNotFoundFault(e.getMessage());
        }
        GetPaymentStatusResponse response = new GetPaymentStatusResponse();
        response.setReference(p.getReference());
        response.setStatus(p.getStatus().name());
        response.setAmount(p.getAmount());
        response.setCurrency(p.getCurrency());
        response.setStatusReason(p.getStatusReason());
        response.setLastUpdated(p.getUpdatedAt().toString());
        return response;
    }

    /** Returned to the caller as a SOAP Client fault instead of a generic server error. */
    @SoapFault(faultCode = FaultCode.CLIENT)
    public static class PaymentNotFoundFault extends RuntimeException {
        public PaymentNotFoundFault(String message) {
            super(message);
        }
    }
}
