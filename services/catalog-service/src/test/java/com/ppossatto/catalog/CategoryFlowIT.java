package com.ppossatto.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.Filter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.GenericContainer;

/** The categories through the API, with a real Postgres, a real Valkey and the access rules. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CategoryFlowIT {

    private static final String ADMIN = "/api/v1/admin/categories";

    @Autowired
    WebApplicationContext context;

    @Autowired
    Filter springSecurityFilterChain;

    @Autowired
    JdbcClient db;

    @Autowired
    CacheManager caches;

    @Autowired
    MeterRegistry metrics;

    @Autowired
    GenericContainer<?> valkey;

    @MockitoBean
    JwtDecoder jwtDecoder;

    MockMvcTester mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcTester.from(
                context,
                builder -> builder.addFilters(springSecurityFilterChain).build());
        given(jwtDecoder.decode("admin")).willReturn(token("admin"));
        given(jwtDecoder.decode("customer")).willReturn(token("customer"));
        db.sql("DELETE FROM product").update();
        db.sql("DELETE FROM category WHERE parent_id IS NOT NULL").update();
        db.sql("DELETE FROM category").update();
        caches.getCache("categories").clear();
    }

    @Test
    void theStoreShowsOnlyCategoriesWithSomethingToSell() {
        String electronics = create("Electronics", null, "ACTIVE");
        createProduct(create("Headphones", electronics, "ACTIVE"), "ACTIVE");
        createProduct(create("Hidden sub", electronics, "HIDDEN"), "ACTIVE");
        create("Empty sub", electronics, "ACTIVE");
        create("Empty", null, "ACTIVE");
        createProduct(create("Drafts", null, "ACTIVE"), "DRAFT");
        String hidden = create("Hidden", null, "HIDDEN");
        createProduct(create("Sub of hidden", hidden, "ACTIVE"), "ACTIVE");
        String audio = create("Áudio", null, "ACTIVE");
        createProduct(audio, "ACTIVE");
        createProduct(audio, "ACTIVE");

        MvcTestResult shown = shown();
        assertThat(shown)
                .bodyJson()
                .extractingPath("$.items[*].name")
                .asArray()
                .containsExactly("Áudio", "Electronics");
        assertThat(shown).bodyJson().isLenientlyEqualTo("""
                {"items": [
                  {"name": "Áudio", "slug": "audio", "productCount": 2, "subcategories": []},
                  {"name": "Electronics", "productCount": 1, "subcategories": [
                    {"name": "Headphones", "slug": "headphones", "productCount": 1}]}
                ]}
                """);
    }

    @Test
    void theAdminSeesEveryCategoryAfterItsParent() {
        String electronics = create("Electronics", null, "ACTIVE");
        create("Books", null, "HIDDEN");
        createProduct(create("Audio", electronics, "ACTIVE"), "DRAFT");

        MvcTestResult all = send(HttpMethod.GET, ADMIN, "admin", null);
        assertThat(all)
                .bodyJson()
                .extractingPath("$.items[*].name")
                .asArray()
                .containsExactly("Books", "Electronics", "Audio");
        assertThat(all).bodyJson().isLenientlyEqualTo("""
                {"items": [
                  {"name": "Books", "status": "HIDDEN", "productCount": 0, "version": 0},
                  {"name": "Electronics", "status": "ACTIVE", "productCount": 0, "version": 0},
                  {"name": "Audio", "parent": {"id": "%s", "slug": "electronics"}, "productCount": 1}
                ]}
                """.formatted(electronics));
    }

    @Test
    void changesACategory() {
        String id = create("Audio", null, "ACTIVE");

        MvcTestResult updated = update(id, "Sound", "sound", null, 0);

        assertThat(updated).hasStatusOk();
        assertThat(updated).bodyJson().extractingPath("$.slug").isEqualTo("sound");
        assertThat(updated).bodyJson().extractingPath("$.version").isEqualTo(1);
        assertThat(update(id, "Other", "other", null, 0)).hasStatus(409); // the old version
    }

    @Test
    void theSlugIsUnique() {
        create("Audio", null, "ACTIVE");
        String video = create("Video", null, "ACTIVE");

        MvcTestResult repeated = post("Áudio", null, "ACTIVE");
        assertThat(repeated).hasStatus(409);
        assertThat(repeated).bodyJson().extractingPath("$.detail").isEqualTo("Slug already in use: audio");
        assertThat(update(video, "Video", "audio", null, 0)).hasStatus(409);
    }

    @Test
    void thereAreOnlyTwoLevels() {
        String first = create("First", null, "ACTIVE");
        String second = create("Second", first, "ACTIVE");
        String other = create("Other", null, "ACTIVE");

        assertThat(post("Third", second, "ACTIVE")).hasStatus(422);
        assertThat(post("Orphan", UUID.randomUUID().toString(), "ACTIVE")).hasStatus(422);
        assertThat(update(first, "First", "first", other, 0)).hasStatus(422);
        assertThat(update(other, "Other", "other", other, 0)).hasStatus(422);
    }

    @Test
    void aCategoryInUseCannotBeDeleted() {
        String parent = create("Parent", null, "ACTIVE");
        String child = create("Child", parent, "ACTIVE");
        createProduct(child, "HIDDEN");

        assertThat(delete(parent)).hasStatus(409);
        assertThat(delete(child)).hasStatus(409);

        db.sql("UPDATE product SET deleted_at = now()").update();
        assertThat(delete(child)).hasStatus(204);
        assertThat(delete(parent)).hasStatus(204);
        assertThat(delete(parent)).hasStatus(404);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"status": "ACTIVE"}
            {"name": " ", "status": "ACTIVE"}
            {"name": "Audio"}
            {"name": "Audio", "status": "OTHER"}
            {"name": "Audio", "status": "ACTIVE", "slug": "Not a slug"}
            """)
    void rejectsInvalidValues(String body) {
        assertThat(send(HttpMethod.POST, ADMIN, "admin", body)).hasStatus(400);
    }

    @ParameterizedTest
    @CsvSource({
        "GET,    ''",
        "POST,   ''",
        "PUT,    /3c1d2b7a-9e4f-4d6b-8a5c-2f7e1b0d4c22",
        "DELETE, /3c1d2b7a-9e4f-4d6b-8a5c-2f7e1b0d4c22"
    })
    void onlyTheAdminManagesCategories(String method, String path) {
        assertThat(send(HttpMethod.valueOf(method), ADMIN + path, "customer", "{}"))
                .hasStatus(403);
    }

    @Test
    void theStoreListIsCachedUntilACategoryChanges() {
        String id = create("Audio", null, "ACTIVE");
        createProduct(id, "ACTIVE");
        assertThat(shown()).bodyJson().extractingPath("$.items[0].name").isEqualTo("Audio");

        db.sql("UPDATE category SET name = 'Behind the cache'").update();
        assertThat(shown()).bodyJson().extractingPath("$.items[0].name").isEqualTo("Audio");

        update(id, "Sound", "sound", null, 0);
        assertThat(shown()).bodyJson().extractingPath("$.items[0].name").isEqualTo("Sound");
    }

    @Test
    void withoutValkeyTheListComesFromTheDatabase() {
        createProduct(create("Audio", null, "ACTIVE"), "ACTIVE");
        double errors = cacheErrors();

        valkey.getDockerClient().pauseContainerCmd(valkey.getContainerId()).exec();
        try {
            assertThat(shown())
                    .hasStatusOk()
                    .bodyJson()
                    .extractingPath("$.items[0].name")
                    .isEqualTo("Audio");
            assertThat(post("Video", null, "ACTIVE")).hasStatus(201);
        } finally {
            valkey.getDockerClient()
                    .unpauseContainerCmd(valkey.getContainerId())
                    .exec();
        }

        assertThat(cacheErrors()).isGreaterThan(errors);
    }

    private double cacheErrors() {
        return metrics.find("dependency.errors").tag("dependency", "cache").counters().stream()
                .mapToDouble(Counter::count)
                .sum();
    }

    private MvcTestResult shown() {
        return mvc.get().uri("/api/v1/categories").exchange();
    }

    /** Returns the id. */
    private String create(String name, String parentId, String status) {
        MvcTestResult created = post(name, parentId, status);
        assertThat(created).hasStatus(201);
        return db.sql("SELECT id FROM category WHERE name = ?")
                .param(name)
                .query(UUID.class)
                .single()
                .toString();
    }

    private MvcTestResult post(String name, String parentId, String status) {
        return send(HttpMethod.POST, ADMIN, "admin", """
                {"name": "%s", "parentId": %s, "status": "%s"}
                """.formatted(name, json(parentId), status));
    }

    private MvcTestResult update(String id, String name, String slug, String parentId, int version) {
        return send(HttpMethod.PUT, ADMIN + "/" + id, "admin", """
                {"name": "%s", "slug": "%s", "parentId": %s, "status": "ACTIVE", "version": %d}
                """.formatted(name, slug, json(parentId), version));
    }

    private MvcTestResult delete(String id) {
        return send(HttpMethod.DELETE, ADMIN + "/" + id, "admin", null);
    }

    private MvcTestResult send(HttpMethod method, String path, String token, String body) {
        MockMvcTester.MockMvcRequestBuilder request =
                mvc.method(method).uri(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return request.exchange();
    }

    private static String json(String value) {
        return value == null ? "null" : '"' + value + '"';
    }

    private void createProduct(String categoryId, String status) {
        UUID id = UUID.randomUUID();
        db.sql("""
                   INSERT INTO product (id, seller_id, category_id, sku, name, description, price_cents, currency, status)
                   VALUES (?, '00000000-0000-4000-8000-000000000000', ?, ?, 'Mug', '', 999, 'EUR', ?)
                   """)
                .params(id, UUID.fromString(categoryId), id.toString(), status)
                .update();
    }

    private static Jwt token(String role) {
        return Jwt.withTokenValue(role)
                .header("alg", "none")
                .subject("00000000-0000-4000-8000-000000000001")
                .claim("realm_access", Map.of("roles", List.of(role)))
                .build();
    }
}
