package com.snigdha.payments.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RoleMappingUserDetailsServiceTest {

    private final RoleMappingUserDetailsService service = new RoleMappingUserDetailsService(List.of("Bob"));

    @Test
    void everyUserIsAnOperator() {
        assertThat(roles(service.loadUserByUsername("alice"))).containsExactly("ROLE_PAYMENTS_OPERATOR");
    }

    @Test
    void approverMatchesKerberosPrincipalIgnoringRealmAndCase() {
        assertThat(roles(service.loadUserByUsername("bob@EXAMPLE.COM")))
                .containsExactlyInAnyOrder("ROLE_PAYMENTS_OPERATOR", "ROLE_PAYMENTS_APPROVER");
    }

    @Test
    void blankUserIsRejected() {
        assertThatThrownBy(() -> service.loadUserByUsername(" "))
                .isInstanceOf(UsernameNotFoundException.class);
    }

    private static List<String> roles(UserDetails user) {
        return user.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
    }
}
