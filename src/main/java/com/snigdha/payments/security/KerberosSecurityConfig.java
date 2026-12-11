package com.snigdha.payments.security;

import jakarta.servlet.ServletException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.kerberos.authentication.KerberosServiceAuthenticationProvider;
import org.springframework.security.kerberos.authentication.sun.SunJaasKerberosTicketValidator;
import org.springframework.security.kerberos.web.authentication.SpnegoAuthenticationProcessingFilter;
import org.springframework.security.kerberos.web.authentication.SpnegoEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;

import java.util.List;

/**
 * Kerberos single sign-on over HTTP using SPNEGO.
 *
 * <ol>
 *   <li>An unauthenticated request gets 401 with "WWW-Authenticate: Negotiate".</li>
 *   <li>The client gets a service ticket for HTTP/host@REALM from the KDC and resends the
 *       request with "Authorization: Negotiate &lt;base64 token&gt;".</li>
 *   <li>The ticket validator decrypts the token with the service key from the keytab;
 *       no password ever reaches this app.</li>
 * </ol>
 * The JVM also needs -Djava.security.krb5.conf pointing at the realm's krb5.conf.
 */
@Configuration
@ConditionalOnProperty(name = "app.security.mode", havingValue = "kerberos")
public class KerberosSecurityConfig {

    /** Only the pre-authenticated modes define this, so basic mode keeps a single UserDetailsService. */
    @Bean
    public RoleMappingUserDetailsService roleMappingUserDetailsService(
            @Value("${app.security.approvers}") List<String> approvers) {
        return new RoleMappingUserDetailsService(approvers);
    }


    /** Logs in as the service principal from the keytab at startup, so a bad keytab fails fast. */
    @Bean
    public SunJaasKerberosTicketValidator kerberosTicketValidator(
            @Value("${app.security.kerberos.service-principal}") String servicePrincipal,
            @Value("${app.security.kerberos.keytab}") String keytab,
            @Value("${app.security.kerberos.debug:false}") boolean debug) {
        SunJaasKerberosTicketValidator validator = new SunJaasKerberosTicketValidator();
        validator.setServicePrincipal(servicePrincipal);
        validator.setKeyTabLocation(new FileSystemResource(keytab));
        validator.setDebug(debug);
        return validator;
    }

    @Bean
    public SecurityFilterChain kerberosSecurity(HttpSecurity http,
                                                SunJaasKerberosTicketValidator validator,
                                                RoleMappingUserDetailsService users) throws Exception {
        KerberosServiceAuthenticationProvider provider = new KerberosServiceAuthenticationProvider();
        provider.setTicketValidator(validator);
        provider.setUserDetailsService(users);
        provider.afterPropertiesSet();

        // Built here rather than as a @Bean so Spring Boot does not also register it as a servlet filter
        SpnegoAuthenticationProcessingFilter spnegoFilter = new SpnegoAuthenticationProcessingFilter();
        spnegoFilter.setAuthenticationManager(new ProviderManager(provider));
        try {
            spnegoFilter.afterPropertiesSet();
        } catch (ServletException e) {
            throw new IllegalStateException("Invalid SPNEGO filter configuration", e);
        }

        SecurityCommon.applyCommonRules(http);
        http.exceptionHandling(e -> e.authenticationEntryPoint(new SpnegoEntryPoint()))
                .addFilterBefore(spnegoFilter, BasicAuthenticationFilter.class);
        return http.build();
    }
}
