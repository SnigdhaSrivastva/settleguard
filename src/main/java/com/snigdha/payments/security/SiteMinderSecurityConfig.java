package com.snigdha.payments.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsByNameServiceWrapper;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationProvider;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;

import java.util.HashSet;
import java.util.List;

/**
 * SiteMinder-style pre-authentication: the SSO agent in front of the app logs the user in
 * and forwards the identity in the SM_USER header; this app maps it to roles.
 */
@Configuration
@ConditionalOnProperty(name = "app.security.mode", havingValue = "siteminder")
public class SiteMinderSecurityConfig {

    /** Only the pre-authenticated modes define this, so basic mode keeps a single UserDetailsService. */
    @Bean
    public RoleMappingUserDetailsService roleMappingUserDetailsService(
            @Value("${app.security.approvers}") List<String> approvers) {
        return new RoleMappingUserDetailsService(approvers);
    }


    @Bean
    public SecurityFilterChain siteMinderSecurity(HttpSecurity http,
                                                  RoleMappingUserDetailsService users,
                                                  @Value("${app.security.siteminder.trusted-proxies}")
                                                  List<String> trustedProxies) throws Exception {
        PreAuthenticatedAuthenticationProvider provider = new PreAuthenticatedAuthenticationProvider();
        provider.setPreAuthenticatedUserDetailsService(
                new UserDetailsByNameServiceWrapper<PreAuthenticatedAuthenticationToken>(users));

        SiteMinderHeaderFilter filter = new SiteMinderHeaderFilter(new HashSet<>(trustedProxies));
        filter.setAuthenticationManager(new ProviderManager(provider));

        SecurityCommon.applyCommonRules(http);
        http.addFilter(filter)
                .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
        return http.build();
    }
}
