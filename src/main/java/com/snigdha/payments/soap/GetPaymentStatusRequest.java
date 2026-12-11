package com.snigdha.payments.soap;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;

/** JAXB binding for the GetPaymentStatusRequest element in payments.xsd. */
@XmlRootElement(name = "GetPaymentStatusRequest", namespace = PaymentStatusEndpoint.NAMESPACE)
@XmlAccessorType(XmlAccessType.FIELD)
public class GetPaymentStatusRequest {

    @XmlElement(namespace = PaymentStatusEndpoint.NAMESPACE, required = true)
    private String reference;

    public String getReference() {
        return reference;
    }

    public void setReference(String reference) {
        this.reference = reference;
    }
}
