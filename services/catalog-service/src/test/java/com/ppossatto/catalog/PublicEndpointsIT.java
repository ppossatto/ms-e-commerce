package com.ppossatto.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.context.WebApplicationContext;

/**
 * Only the operations with "security: []" in the contract work without login.
 * The controllers of the products arrive with #6: until then a 404 means that the rules let the request pass.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class PublicEndpointsIT {

    private static final String PRODUCT = "/api/v1/products/5d0c7a52-2c0e-4a7d-9a53-1f1d7f3f0c01";

    @Autowired
    WebApplicationContext context;

    @Autowired
    Filter springSecurityFilterChain;

    MockMvcTester mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcTester.from(
                context,
                builder -> builder.addFilters(springSecurityFilterChain).build());
    }

    @ParameterizedTest
    @CsvSource({
        "GET,    /api/v1/products,             404",
        "GET,    " + PRODUCT + ",              404",
        "POST,   /api/v1/products,             401",
        "DELETE, " + PRODUCT + ",              401",
        "GET,    " + PRODUCT + "/other,        401",
        "GET,    /api/v1/categories,           200",
        "POST,   /api/v1/categories,           401",
        "GET,    /api/v1/admin/categories,     401",
        "GET,    /api/v1/admin/products,       401",
        "POST,   /api/v1/admin/products,       401"
    })
    void withoutToken(String method, String path, int status) {
        assertThat(mvc.method(HttpMethod.valueOf(method)).uri(path)).hasStatus(status);
    }
}
