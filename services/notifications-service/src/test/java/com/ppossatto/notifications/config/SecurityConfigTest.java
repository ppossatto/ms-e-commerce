package com.ppossatto.notifications.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class SecurityConfigTest {

    private static final String SUB = "00000000-0000-4000-8000-000000000002";

    @Test
    void theUserIsTheSubNotTheUsername() {
        assertThat(authenticate(token()).getName()).isEqualTo(SUB);
    }

    @Test
    void theRealmRolesBecomeAuthorities() {
        Jwt.Builder token = token().claim("realm_access", Map.of("roles", List.of("customer", "seller")));

        assertThat(authenticate(token).getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .contains("ROLE_customer", "ROLE_seller");
    }

    @Test
    void aTokenWithoutRolesHasNone() {
        assertThat(authenticate(token()).getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .noneMatch(authority -> authority.startsWith("ROLE_"));
    }

    private static AbstractAuthenticationToken authenticate(Jwt.Builder token) {
        return SecurityConfig.keycloakConverter().convert(token.build());
    }

    private static Jwt.Builder token() {
        return Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject(SUB)
                .claim("preferred_username", "customer@example.com");
    }
}
