package com.snigdha.payments.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;

/**
 * Settings shared by every security mode. Choose the mode with app.security.mode:
 * basic (local development), siteminder (header pre-authentication), kerberos (SPNEGO).
 */
@Configuration
@EnableMethodSecurity
public class SecurityCommon {

    /** URL rules that are the same in every mode. */
    static void applyCommonRules(HttpSecurity http) throws Exception {
        http
                // Stateless REST and SOAP APIs: every request carries its own credentials
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/index.html", "/app.js", "/app.css",
                                "/actuator/health", "/ws/payments.wsdl").permitAll()
                        .anyRequest().authenticated());
    }
}
