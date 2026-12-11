package com.snigdha.payments.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ws.config.annotation.EnableWs;
import org.springframework.ws.wsdl.wsdl11.DefaultWsdl11Definition;
import org.springframework.xml.xsd.SimpleXsdSchema;
import org.springframework.xml.xsd.XsdSchema;

/**
 * Spring Web Services setup. Spring Boot registers the MessageDispatcherServlet at /ws/*
 * (spring.webservices.path); the bean named "payments" publishes the WSDL generated
 * from payments.xsd at /ws/payments.wsdl.
 */
@EnableWs
@Configuration
public class WebServiceConfig {

    @Bean(name = "payments")
    public DefaultWsdl11Definition paymentsWsdl(XsdSchema paymentsSchema) {
        DefaultWsdl11Definition wsdl = new DefaultWsdl11Definition();
        wsdl.setPortTypeName("PaymentsPort");
        wsdl.setLocationUri("/ws");
        wsdl.setTargetNamespace("http://snigdha.com/payments/soap");
        wsdl.setSchema(paymentsSchema);
        return wsdl;
    }

    @Bean
    public XsdSchema paymentsSchema() {
        return new SimpleXsdSchema(new ClassPathResource("xsd/payments.xsd"));
    }
}
