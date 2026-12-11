package com.snigdha.payments.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.web.authentication.preauth.RequestHeaderAuthenticationFilter;

import java.util.Set;

/**
 * Reads the user name that a CA/Broadcom SiteMinder Web Agent (or any SSO reverse proxy)
 * puts in the SM_USER header after it has authenticated the user.
 *
 * <p>The header is only trusted when the request comes from a known proxy address.
 * Without that check anyone who can reach the app directly could send
 * "SM_USER: admin" and log in as admin.</p>
 */
public class SiteMinderHeaderFilter extends RequestHeaderAuthenticationFilter {

    public static final String HEADER = "SM_USER";

    private final Set<String> trustedProxies;

    public SiteMinderHeaderFilter(Set<String> trustedProxies) {
        this.trustedProxies = Set.copyOf(trustedProxies);
        setPrincipalRequestHeader(HEADER);
        // A missing header means "not authenticated", which leads to a 401, not a 500
        setExceptionIfHeaderMissing(false);
    }

    @Override
    protected Object getPreAuthenticatedPrincipal(HttpServletRequest request) {
        if (!trustedProxies.contains(request.getRemoteAddr())) {
            logger.warn("Ignoring " + HEADER + " header from untrusted address " + request.getRemoteAddr());
            return null;
        }
        Object principal = super.getPreAuthenticatedPrincipal(request);
        if (principal instanceof String name && name.isBlank()) {
            return null;
        }
        return principal;
    }
}
