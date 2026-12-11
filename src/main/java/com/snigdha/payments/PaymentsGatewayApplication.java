package com.snigdha.payments;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class PaymentsGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(PaymentsGatewayApplication.class, args);
    }
}
