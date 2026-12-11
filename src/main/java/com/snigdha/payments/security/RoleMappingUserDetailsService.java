package com.snigdha.payments.security;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Maps an already-authenticated identity (from Kerberos or the SiteMinder header) to roles.
 * Kerberos and SiteMinder prove WHO the user is; this class decides WHAT they may do.
 * Every user is a PAYMENTS_OPERATOR; users listed in app.security.approvers are also
 * PAYMENTS_APPROVER. A Kerberos realm suffix (alice@EXAMPLE.COM) is ignored for matching.
 */
public class RoleMappingUserDetailsService implements UserDetailsService {

    private final Set<String> approvers;

    public RoleMappingUserDetailsService(List<String> approvers) {
        this.approvers = approvers.stream()
                .map(RoleMappingUserDetailsService::shortName)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new UsernameNotFoundException("Empty user name");
        }
        List<String> roles = new ArrayList<>(List.of("PAYMENTS_OPERATOR"));
        if (approvers.contains(shortName(username))) {
            roles.add("PAYMENTS_APPROVER");
        }
        // Pre-authenticated: there is no password to check here
        return User.withUsername(username)
                .password("N/A")
                .roles(roles.toArray(String[]::new))
                .build();
    }

    static String shortName(String principal) {
        int at = principal.indexOf('@');
        String name = at >= 0 ? principal.substring(0, at) : principal;
        return name.trim().toLowerCase(Locale.ROOT);
    }
}
