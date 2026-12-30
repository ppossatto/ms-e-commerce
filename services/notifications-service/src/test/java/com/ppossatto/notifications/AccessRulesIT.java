package com.ppossatto.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import jakarta.servlet.Filter;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.context.WebApplicationContext;

/**
 * Access rules shared by every service (ADR 0005), with the real security filters and without Keycloak.
 * No controller has these paths: a 404 means that the rules let the request pass.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AccessRulesIT {

    @Autowired
    WebApplicationContext context;

    @Autowired
    Filter springSecurityFilterChain;

    @MockitoBean
    JwtDecoder jwtDecoder;

    MockMvcTester mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcTester.from(
                context,
                builder -> builder.addFilters(springSecurityFilterChain).build());
    }

    @ParameterizedTest
    @CsvSource({"/api/v1/access-rules", "/api/v1/admin/access-rules", "/api/v1/seller/access-rules"})
    void withoutTokenAnswers401(String path) {
        assertThat(mvc.get().uri(path)).hasStatus(401);
    }

    @ParameterizedTest
    @CsvSource({
        "/api/v1/access-rules,        customer, 404",
        "/api/v1/access-rules,        admin,    403",
        "/api/v1/access-rules,        seller,   403",
        "/api/v1/admin/access-rules,  customer, 403",
        "/api/v1/admin/access-rules,  seller,   403",
        "/api/v1/admin/access-rules,  admin,    404",
        "/api/v1/seller/access-rules, customer, 403",
        "/api/v1/seller/access-rules, admin,    403",
        "/api/v1/seller/access-rules, seller,   404"
    })
    void eachRoleReachesOnlyItsPaths(String path, String role, int status) {
        given(jwtDecoder.decode("token")).willReturn(tokenWithRole(role));

        assertThat(mvc.get().uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer token"))
                .hasStatus(status);
    }

    private static Jwt tokenWithRole(String role) {
        return Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject("00000000-0000-4000-8000-000000000001")
                .claim("realm_access", Map.of("roles", List.of(role)))
                .build();
    }
}
