package com.snigdha.payments.soap;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlType;

import java.math.BigDecimal;

/** JAXB binding for the GetPaymentStatusResponse element in payments.xsd. */
@XmlRootElement(name = "GetPaymentStatusResponse", namespace = PaymentStatusEndpoint.NAMESPACE)
@XmlAccessorType(XmlAccessType.FIELD)
@XmlType(propOrder = {"reference", "status", "amount", "currency", "statusReason", "lastUpdated"})
public class GetPaymentStatusResponse {

    @XmlElement(namespace = PaymentStatusEndpoint.NAMESPACE, required = true)
    private String reference;

    @XmlElement(namespace = PaymentStatusEndpoint.NAMESPACE, required = true)
    private String status;

    @XmlElement(namespace = PaymentStatusEndpoint.NAMESPACE, required = true)
    private BigDecimal amount;

    @XmlElement(namespace = PaymentStatusEndpoint.NAMESPACE, required = true)
    private String currency;

    @XmlElement(namespace = PaymentStatusEndpoint.NAMESPACE)
    private String statusReason;

    // ISO-8601 instant, which is a valid xs:dateTime
    @XmlElement(namespace = PaymentStatusEndpoint.NAMESPACE, required = true)
    private String lastUpdated;

    public String getReference() { return reference; }
    public void setReference(String reference) { this.reference = reference; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getStatusReason() { return statusReason; }
    public void setStatusReason(String statusReason) { this.statusReason = statusReason; }
    public String getLastUpdated() { return lastUpdated; }
    public void setLastUpdated(String lastUpdated) { this.lastUpdated = lastUpdated; }
}
