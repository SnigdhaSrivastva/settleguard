package com.snigdha.payments.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SiteMinderHeaderFilterTest {

    private final SiteMinderHeaderFilter filter = new SiteMinderHeaderFilter(Set.of("10.0.0.5"));

    @Test
    void acceptsHeaderFromTrustedProxy() {
        MockHttpServletRequest request = request("10.0.0.5", "bob");
        assertThat(filter.getPreAuthenticatedPrincipal(request)).isEqualTo("bob");
    }

    @Test
    void ignoresHeaderFromUntrustedAddress() {
        MockHttpServletRequest request = request("203.0.113.9", "admin");
        assertThat(filter.getPreAuthenticatedPrincipal(request)).isNull();
    }

    @Test
    void missingOrBlankHeaderMeansNotAuthenticated() {
        MockHttpServletRequest noHeader = new MockHttpServletRequest();
        noHeader.setRemoteAddr("10.0.0.5");
        assertThat(filter.getPreAuthenticatedPrincipal(noHeader)).isNull();
        assertThat(filter.getPreAuthenticatedPrincipal(request("10.0.0.5", "  "))).isNull();
    }

    private static MockHttpServletRequest request(String remoteAddr, String user) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remoteAddr);
        request.addHeader(SiteMinderHeaderFilter.HEADER, user);
        return request;
    }
}
