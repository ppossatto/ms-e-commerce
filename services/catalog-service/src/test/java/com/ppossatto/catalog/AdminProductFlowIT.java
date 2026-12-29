package com.ppossatto.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.Filter;
import java.nio.charset.StandardCharsets;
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

/** The products of the admin through the API, with a real Postgres, a real Valkey and the access rules. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AdminProductFlowIT {

    private static final String PRODUCTS = "/api/v1/admin/products";
    private static final String UNKNOWN = "5d0c7a52-2c0e-4a7d-9a53-1f1d7f3f0c01";

    @Autowired
    WebApplicationContext context;

    @Autowired
    Filter springSecurityFilterChain;

    @Autowired
    JdbcClient db;

    @Autowired
    CacheManager caches;

    @MockitoBean
    JwtDecoder jwtDecoder;

    MockMvcTester mvc;
    String audio;
    String headphones;

    @BeforeEach
    void setUp() {
        mvc = MockMvcTester.from(
                context,
                builder -> builder.addFilters(springSecurityFilterChain).build());
        given(jwtDecoder.decode("admin")).willReturn(token("admin"));
        given(jwtDecoder.decode("customer")).willReturn(token("customer"));
        db.sql("TRUNCATE category CASCADE").update(); // also the products, with their stock and images
        caches.getCache("categories").clear();
        audio = createCategory("audio", null);
        headphones = createCategory("headphones", audio);
    }

    @Test
    void createsADraftWithItsStock() {
        MvcTestResult created = post("SKU-1", "Mug", audio, "EUR");

        assertThat(created).hasStatus(201);
        assertThat(created).bodyJson().isLenientlyEqualTo("""
                {
                  "sku": "SKU-1", "name": "Mug", "description": "White",
                  "category": {"id": "%s", "name": "audio", "slug": "audio"},
                  "price": {"amount": 999, "currency": "EUR"},
                  "stock": {"onHand": 25, "reserved": 0, "available": 25},
                  "status": "DRAFT", "images": [], "version": 0
                }
                """.formatted(audio));
        String location = created.getResponse().getHeader("Location");
        assertThat(send(HttpMethod.GET, location, "admin", null)).hasStatusOk();
    }

    @Test
    void theSkuIsUniqueAlsoAfterDeletingTheProduct() {
        String id = create("SKU-1", "Mug", audio);
        String other = create("SKU-2", "Cup", audio);

        assertThat(post("SKU-1", "Other", audio, "EUR")).hasStatus(409);
        assertThat(update(other, "SKU-1", audio, "DRAFT", 0)).hasStatus(409);

        assertThat(delete(id)).hasStatus(204);
        assertThat(post("SKU-1", "Other", audio, "EUR")).hasStatus(409);
    }

    @Test
    void rejectsAnUnknownCategoryAndAnotherCurrency() {
        String id = create("SKU-1", "Mug", audio);

        assertThat(post("SKU-2", "Mug", UNKNOWN, "EUR")).hasStatus(422);
        assertThat(post("SKU-2", "Mug", audio, "USD")).hasStatus(422);
        assertThat(update(id, "SKU-1", UNKNOWN, "DRAFT", 0)).hasStatus(422);
        assertThat(db.sql("SELECT count(*) FROM product").query(Long.class).single())
                .isEqualTo(1);
    }

    @Test
    void anActiveProductNeedsAnImage() {
        String id = create("SKU-1", "Mug", audio);

        assertThat(update(id, "SKU-1", audio, "ACTIVE", 0)).hasStatus(422);

        addImage(id, 1);
        String main = addImage(id, 0);
        MvcTestResult active = update(id, "SKU-1", audio, "ACTIVE", 0);
        assertThat(active).hasStatusOk();
        assertThat(active).bodyJson().extractingPath("$.version").isEqualTo(1);
        assertThat(active)
                .bodyJson()
                .extractingPath("$.images[0].url")
                .isEqualTo("http://localhost:9000/catalog/" + main);
        assertThat(update(id, "SKU-1", audio, "DRAFT", 0)).hasStatus(409); // the old version
    }

    @Test
    void theCategoriesOfTheStoreFollowTheProducts() {
        String id = create("SKU-1", "Mug", audio);
        addImage(id, 0);
        assertThat(shownCategories()).isEmpty();

        update(id, "SKU-1", audio, "ACTIVE", 0);
        assertThat(shownCategories()).containsExactly("audio");

        delete(id);
        assertThat(shownCategories()).isEmpty();
    }

    @Test
    void aDeletedProductDoesNotExist() {
        String id = create("SKU-1", "Mug", audio);

        assertThat(delete(id)).hasStatus(204);

        assertThat(delete(id)).hasStatus(404);
        assertThat(update(id, "SKU-1", audio, "DRAFT", 1)).hasStatus(404);
        assertThat(send(HttpMethod.GET, PRODUCTS + "/" + id, "admin", null)).hasStatus(404);
        assertThat(skusOf("")).isEmpty();
    }

    @Test
    void searchesTheProducts() {
        create("SKU-1", "Red mug", audio);
        String second = create("SKU-2", "Headphones 100%", headphones);
        create("OTHER_3", "Blue mug", createCategory("home", null));
        addImage(second, 0);
        update(second, "SKU-2", headphones, "ACTIVE", 0);

        assertThat(skusOf("")).containsExactly("OTHER_3", "SKU-2", "SKU-1"); // the newest first
        assertThat(skusOf("?q=MUG")).containsExactly("OTHER_3", "SKU-1");
        assertThat(skusOf("?q=sku-")).containsExactly("SKU-2", "SKU-1");
        assertThat(skusOf("?q=_")).containsExactly("OTHER_3");
        assertThat(skusOf("?categoryId=" + audio)).containsExactly("SKU-2", "SKU-1");
        assertThat(skusOf("?categoryId=" + headphones)).containsExactly("SKU-2");
        assertThat(skusOf("?categoryId=" + UNKNOWN)).isEmpty();
        assertThat(skusOf("?status=ACTIVE&q=head")).containsExactly("SKU-2");
    }

    @Test
    void theListHasPages() {
        create("SKU-1", "Mug", audio);
        create("SKU-2", "Mug", audio);
        create("SKU-3", "Mug", audio);

        assertThat(send(HttpMethod.GET, PRODUCTS + "?page=1&size=2", "admin", null))
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"items": [{"sku": "SKU-1"}], "page": 1, "size": 2, "totalItems": 3, "totalPages": 2}
                        """);
    }

    @ParameterizedTest
    @CsvSource({"?size=101", "?size=0", "?page=-1", "?status=OTHER", "?categoryId=abc"})
    void rejectsInvalidParameters(String query) {
        assertThat(send(HttpMethod.GET, PRODUCTS + query, "admin", null)).hasStatus(400);
    }

    @Test
    void rejectsBlankTexts() {
        assertThat(post(" ", "Mug", audio, "EUR")).hasStatus(400);
        assertThat(post("SKU-1", " ", audio, "EUR")).hasStatus(400);
    }

    @ParameterizedTest
    @CsvSource({"GET, ''", "POST, ''", "GET, /" + UNKNOWN, "PUT, /" + UNKNOWN, "DELETE, /" + UNKNOWN})
    void onlyTheAdminManagesProducts(String method, String path) {
        assertThat(send(HttpMethod.valueOf(method), PRODUCTS + path, "customer", "{}"))
                .hasStatus(403);
    }

    private List<String> skusOf(String query) {
        return texts(send(HttpMethod.GET, PRODUCTS + query, "admin", null), "$.items[*].sku");
    }

    private List<String> shownCategories() {
        return texts(mvc.get().uri("/api/v1/categories").exchange(), "$.items[*].slug");
    }

    private static List<String> texts(MvcTestResult result, String path) {
        assertThat(result).hasStatusOk();
        byte[] body = result.getResponse().getContentAsByteArray();
        return JsonPath.read(new String(body, StandardCharsets.UTF_8), path);
    }

    private String createCategory(String name, String parentId) {
        UUID id = UUID.randomUUID();
        db.sql("INSERT INTO category (id, parent_id, name, slug, status) VALUES (?, ?::uuid, ?, ?, 'ACTIVE')")
                .params(id, parentId, name, name)
                .update();
        return id.toString();
    }

    /** Returns the key of the image. Only the row: ProductImageFlowIT uploads real files. */
    private String addImage(String productId, int position) {
        UUID id = UUID.randomUUID();
        String key = "products/" + productId + "/" + id + ".webp";
        db.sql("""
                   INSERT INTO product_image (id, product_id, object_key, content_type, size_bytes, position)
                   VALUES (?, ?::uuid, ?, 'image/webp', 1000, ?)
                   """).params(id, productId, key, position).update();
        return key;
    }

    /** Returns the id. */
    private String create(String sku, String name, String categoryId) {
        assertThat(post(sku, name, categoryId, "EUR")).hasStatus(201);
        return db.sql("SELECT id FROM product WHERE sku = ?")
                .param(sku)
                .query(UUID.class)
                .single()
                .toString();
    }

    private MvcTestResult post(String sku, String name, String categoryId, String currency) {
        return send(HttpMethod.POST, PRODUCTS, "admin", """
                {
                  "sku": "%s", "name": "%s", "description": "White", "categoryId": "%s",
                  "price": {"amount": 999, "currency": "%s"}, "initialStock": 25
                }
                """.formatted(sku, name, categoryId, currency));
    }

    private MvcTestResult update(String id, String sku, String categoryId, String status, int version) {
        return send(HttpMethod.PUT, PRODUCTS + "/" + id, "admin", """
                {
                  "sku": "%s", "name": "Headphones", "description": "", "categoryId": "%s",
                  "price": {"amount": 1299, "currency": "EUR"}, "status": "%s", "version": %d
                }
                """.formatted(sku, categoryId, status, version));
    }

    private MvcTestResult delete(String id) {
        return send(HttpMethod.DELETE, PRODUCTS + "/" + id, "admin", null);
    }

    private MvcTestResult send(HttpMethod method, String uri, String token, String body) {
        MockMvcTester.MockMvcRequestBuilder request =
                mvc.method(method).uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return request.exchange();
    }

    private static Jwt token(String role) {
        return Jwt.withTokenValue(role)
                .header("alg", "none")
                .subject("00000000-0000-4000-8000-000000000001")
                .claim("realm_access", Map.of("roles", List.of(role)))
                .build();
    }
}
