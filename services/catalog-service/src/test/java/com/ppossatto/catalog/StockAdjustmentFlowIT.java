package com.ppossatto.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import jakarta.servlet.Filter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;

/** The stock adjustments through the API, with a real Postgres and the access rules. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class StockAdjustmentFlowIT {

    private static final String ADMIN = "00000000-0000-4000-8000-000000000001";

    @Autowired
    WebApplicationContext context;

    @Autowired
    Filter springSecurityFilterChain;

    @Autowired
    JdbcClient db;

    @MockitoBean
    JwtDecoder jwtDecoder;

    MockMvcTester mvc;
    UUID product;

    @BeforeEach
    void setUp() {
        mvc = MockMvcTester.from(
                context,
                builder -> builder.addFilters(springSecurityFilterChain).build());
        given(jwtDecoder.decode("admin")).willReturn(token("admin"));
        given(jwtDecoder.decode("customer")).willReturn(token("customer"));
        db.sql("TRUNCATE category CASCADE").update(); // also the products, with their stock and adjustments
        product = createProduct(10, 2);
    }

    @Test
    void addsUnitsAndKeepsWhoDidIt() {
        MvcTestResult result = adjust(product, UUID.randomUUID(), 5);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().isStrictlyEqualTo("""
                {"onHand": 15, "reserved": 2, "available": 13}
                """);
        assertThat(db.sql("SELECT delta, reason, adjusted_by::text, on_hand, reserved FROM stock_adjustment")
                        .query()
                        .singleRow())
                .isEqualTo(
                        Map.of("delta", 5, "reason", "Delivery", "adjusted_by", ADMIN, "on_hand", 15, "reserved", 2));
    }

    @Test
    void theSameKeyChangesTheStockOnce() {
        UUID key = UUID.randomUUID();
        adjust(product, key, 5);
        adjust(product, UUID.randomUUID(), 1);

        assertThat(adjust(product, key, 5))
                .bodyJson()
                .extractingPath("$.onHand")
                .isEqualTo(15); // the first result
        assertThat(onHand()).isEqualTo(16);
    }

    @Test
    void aKeyCannotBeUsedForAnotherAdjustment() {
        UUID key = UUID.randomUUID();
        UUID other = createProduct(10, 0);
        adjust(product, key, 5);

        assertThat(adjust(product, key, 6)).hasStatus(422);
        assertThat(adjust(other, key, 5)).hasStatus(422);
        assertThat(onHand()).isEqualTo(15);
    }

    @Test
    void adjustmentsAtTheSameTimeAreAllApplied() throws Exception {
        UUID repeated = UUID.randomUUID();
        List<Callable<MvcTestResult>> calls = Stream.of(
                        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), repeated, repeated, repeated)
                .map(key -> (Callable<MvcTestResult>) () -> adjust(product, key, 5))
                .toList();

        try (ExecutorService threads = Executors.newFixedThreadPool(calls.size())) {
            for (Future<MvcTestResult> result : threads.invokeAll(calls)) {
                assertThat(result.get()).hasStatusOk();
            }
        }

        assertThat(onHand()).isEqualTo(10 + 4 * 5); // three keys, and the repeated one only once
    }

    @Test
    void theReservedUnitsStay() {
        assertThat(adjust(product, UUID.randomUUID(), -9)).hasStatus(422);
        assertThat(onHand()).isEqualTo(10);

        assertThat(adjust(product, UUID.randomUUID(), -8)).hasStatusOk();
        assertThat(onHand()).isEqualTo(2);
    }

    @Test
    void anUnknownOrDeletedProductIsNotFound() {
        assertThat(adjust(UUID.randomUUID(), UUID.randomUUID(), 5)).hasStatus(404);

        db.sql("UPDATE product SET deleted_at = now()").update();
        assertThat(adjust(product, UUID.randomUUID(), 5)).hasStatus(404);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"delta\": 0}", "{\"delta\": 1000001}", "{\"delta\": -1000001}", "{}"})
    void rejectsInvalidValues(String body) {
        assertThat(send("admin", product, UUID.randomUUID().toString(), body)).hasStatus(400);
    }

    @Test
    void theKeyIsRequiredAndHasToBeAUuid() {
        assertThat(send("admin", product, null, "{\"delta\": 5}")).hasStatus(400);
        assertThat(send("admin", product, "abc", "{\"delta\": 5}")).hasStatus(400);
    }

    @Test
    void onlyTheAdminAdjustsTheStock() {
        assertThat(send("customer", product, UUID.randomUUID().toString(), "{\"delta\": 5}"))
                .hasStatus(403);
    }

    private MvcTestResult adjust(UUID productId, UUID key, int delta) {
        return send("admin", productId, key.toString(), "{\"delta\": %d, \"reason\": \"Delivery\"}".formatted(delta));
    }

    private MvcTestResult send(String token, UUID productId, String key, String body) {
        MockMvcTester.MockMvcRequestBuilder request = mvc.post()
                .uri("/api/v1/admin/products/{id}/stock-adjustments", productId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return request.exchange();
    }

    private int onHand() {
        return db.sql("SELECT on_hand FROM stock WHERE product_id = ?")
                .param(product)
                .query(Integer.class)
                .single();
    }

    private UUID createProduct(int onHand, int reserved) {
        UUID category = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        db.sql("INSERT INTO category (id, name, slug, status) VALUES (?, 'Home', ?, 'ACTIVE')")
                .params(category, "home-" + category)
                .update();
        db.sql("""
                   INSERT INTO product (id, seller_id, category_id, sku, name, description, price_cents, currency, status)
                   VALUES (?, '00000000-0000-4000-8000-000000000000', ?, ?, 'Mug', '', 999, 'EUR', 'DRAFT')
                   """).params(id, category, id.toString()).update();
        db.sql("INSERT INTO stock (product_id, on_hand, reserved) VALUES (?, ?, ?)")
                .params(id, onHand, reserved)
                .update();
        return id;
    }

    private static Jwt token(String role) {
        return Jwt.withTokenValue(role)
                .header("alg", "none")
                .subject(ADMIN)
                .claim("realm_access", Map.of("roles", List.of(role)))
                .build();
    }
}
