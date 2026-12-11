package com.snigdha.payments.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Local development only: HTTP Basic with two demo users so the app runs without a
 * Kerberos KDC or a SiteMinder agent. alice is an operator; bob is also an approver.
 */
@Configuration
@ConditionalOnProperty(name = "app.security.mode", havingValue = "basic", matchIfMissing = true)
public class BasicAuthSecurityConfig {

    @Bean
    public SecurityFilterChain basicSecurity(HttpSecurity http) throws Exception {
        SecurityCommon.applyCommonRules(http);
        http.httpBasic(Customizer.withDefaults());
        return http.build();
    }

    @Bean
    public InMemoryUserDetailsManager demoUsers(@Value("${app.security.demo-password}") String password) {
        PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        return new InMemoryUserDetailsManager(
                User.withUsername("alice").password(encoder.encode(password))
                        .roles("PAYMENTS_OPERATOR").build(),
                User.withUsername("bob").password(encoder.encode(password))
                        .roles("PAYMENTS_OPERATOR", "PAYMENTS_APPROVER").build());
    }
}
