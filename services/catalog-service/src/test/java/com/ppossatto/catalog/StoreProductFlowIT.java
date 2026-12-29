package com.ppossatto.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

/**
 * The products of the store through the API, with a real Postgres.
 * PublicEndpointsIT checks that they need no login.
 */
@SpringBootTest
@Transactional // every test is rolled back
@Import(TestcontainersConfiguration.class)
class StoreProductFlowIT {

    private static final String PRODUCTS = "/api/v1/products";
    private static final String UNKNOWN = "5d0c7a52-2c0e-4a7d-9a53-1f1d7f3f0c01";

    @Autowired
    WebApplicationContext context;

    @Autowired
    JdbcClient db;

    MockMvcTester mvc;
    UUID audio;
    UUID headphones;
    UUID home;
    int created;

    @BeforeEach
    void setUp() {
        mvc = MockMvcTester.from(context);
        audio = createCategory("audio", null);
        headphones = createCategory("headphones", audio);
        home = createCategory("home", null);
    }

    @Test
    void showsAProduct() {
        UUID id = create("Wireless headphones", "Noise cancelling", headphones, 9990);
        setStock(id, 5, 4);
        addRating(id, 13, 3);
        addImage(id, "second.webp", 1);
        addImage(id, "main.webp", 0);

        MvcTestResult product = get("/" + id);

        assertThat(product).hasStatusOk();
        assertThat(product).bodyJson().isStrictlyEqualTo("""
                {
                  "id": "%s", "name": "Wireless headphones", "description": "Noise cancelling",
                  "category": {"id": "%s", "name": "headphones", "slug": "headphones"},
                  "price": {"amount": 9990, "currency": "EUR"},
                  "images": [
                    {"id": "%s", "url": "http://localhost:9000/catalog/main.webp", "position": 0},
                    {"id": "%s", "url": "http://localhost:9000/catalog/second.webp", "position": 1}
                  ],
                  "inStock": true, "ratingAverage": 4.3, "reviewCount": 3
                }
                """.formatted(
                        id, headphones, imageId("main.webp"), imageId("second.webp")));
    }

    @Test
    void theListHasTheMainImageAndNoRatingWithoutReviews() {
        UUID id = create("Mug", "", home, 999);
        addImage(id, "second.webp", 1);
        addImage(id, "main.webp", 0);

        assertThat(get("")).bodyJson().isStrictlyEqualTo("""
                {
                  "items": [{
                    "id": "%s", "name": "Mug", "price": {"amount": 999, "currency": "EUR"},
                    "imageUrl": "http://localhost:9000/catalog/main.webp", "inStock": false, "reviewCount": 0
                  }],
                  "page": 0, "size": 20, "totalItems": 1, "totalPages": 1
                }
                """.formatted(id));
    }

    @ParameterizedTest
    @CsvSource({"status = 'DRAFT'", "status = 'HIDDEN'", "deleted_at = now()"})
    void onlyActiveProductsExist(String change) {
        UUID id = create("Mug", "", home, 999);
        db.sql("UPDATE product SET " + change).update();

        assertThat(get("/" + id)).hasStatus(404);
        assertThat(get("/" + id)).bodyJson().extractingPath("$.detail").isEqualTo("Product not found");
        assertThat(namesOf("")).isEmpty();
    }

    @Test
    void searchesByText() {
        create("Travel case", "For any headphones", home, 100);
        create("Wireless headphones", "Black", headphones, 100);
        create("Men's mug", "Model USB-C 5.1", home, 100);

        assertThat(namesOf("?q=headphones")).containsExactly("Wireless headphones", "Travel case"); // the name first
        assertThat(namesOf("?q=WIRE head")).containsExactly("Wireless headphones");
        assertThat(namesOf("?q=wireless mug")).isEmpty();
        assertThat(namesOf("?q=men's")).containsExactly("Men's mug");
        assertThat(namesOf("?q=usb-c 5.1")).containsExactly("Men's mug");
        assertThat(namesOf("?q=  ")).hasSize(3);
        assertThat(names(mvc.get().uri(PRODUCTS).param("q", "mug\0").exchange()))
                .containsExactly("Men's mug");
    }

    @ParameterizedTest
    @ValueSource(strings = {"!", "|", "(", "\\", "'", ":*", "<->", "the"})
    void aTextWithoutWordsFindsNothing(String text) {
        create("Mug", "", home, 999);

        MvcTestResult result = mvc.get().uri(PRODUCTS).param("q", text).exchange();

        assertThat(names(result)).isEmpty();
    }

    @Test
    void filtersTheProducts() {
        UUID speaker = create("Speaker", "", audio, 5000);
        UUID headset = create("Headset", "", headphones, 9000);
        create("Mug", "", home, 1000);
        setStock(speaker, 3, 3);
        setStock(headset, 3, 2);
        addRating(speaker, 9, 2);
        addRating(headset, 7, 2);

        assertThat(namesOf("?categoryId=" + audio)).containsExactly("Headset", "Speaker");
        assertThat(namesOf("?categoryId=" + headphones)).containsExactly("Headset");
        assertThat(namesOf("?categoryId=" + headphones + "&categoryId=" + home)).containsExactly("Mug", "Headset");
        assertThat(namesOf("?categoryId=" + UNKNOWN)).isEmpty();
        assertThat(namesOf("?minPrice=5000&maxPrice=9000")).containsExactly("Headset", "Speaker");
        assertThat(namesOf("?minPrice=9000&maxPrice=5000")).isEmpty();
        assertThat(namesOf("?minRating=4")).containsExactly("Speaker");
        assertThat(namesOf("?inStock=true")).containsExactly("Headset");
        assertThat(namesOf("?inStock=false")).hasSize(3);
    }

    @Test
    void theRatingFilterUsesTheValueThatTheCustomerSees() {
        addRating(create("Shows 4.0", "", home, 100), 99, 25); // 3.96
        addRating(create("Shows 3.9", "", home, 100), 197, 50); // 3.94

        assertThat(namesOf("?minRating=4")).containsExactly("Shows 4.0");
    }

    @Test
    void sortsTheProducts() {
        UUID first = create("First", "", home, 2000);
        UUID second = create("Second", "", home, 3000);
        create("Third", "", home, 1000);
        addRating(first, 5, 1);
        addRating(second, 4, 1);

        assertThat(namesOf("")).containsExactly("Third", "Second", "First");
        assertThat(namesOf("?sort=NEWEST")).containsExactly("Third", "Second", "First");
        assertThat(namesOf("?sort=PRICE_ASC")).containsExactly("Third", "First", "Second");
        assertThat(namesOf("?sort=PRICE_DESC")).containsExactly("Second", "First", "Third");
        assertThat(namesOf("?sort=RATING")).containsExactly("First", "Second", "Third");
    }

    @Test
    void theListHasPages() {
        create("First", "", home, 100);
        create("Second", "", home, 100);
        create("Third", "", home, 100);

        MvcTestResult page = get("?page=1&size=2");

        assertThat(names(page)).containsExactly("First");
        assertThat(page).bodyJson().extractingPath("$.totalItems").isEqualTo(3);
        assertThat(page).bodyJson().extractingPath("$.totalPages").isEqualTo(2);
    }

    @ParameterizedTest
    @CsvSource({"?minRating=6", "?minPrice=-1", "?sort=OTHER", "?categoryId=abc", "?size=101", "/abc"})
    void rejectsInvalidParameters(String path) {
        assertThat(get(path)).hasStatus(400);
    }

    private MvcTestResult get(String path) {
        return mvc.get().uri(PRODUCTS + path).exchange();
    }

    private List<String> namesOf(String query) {
        return names(get(query));
    }

    private static List<String> names(MvcTestResult result) {
        assertThat(result).hasStatusOk();
        byte[] body = result.getResponse().getContentAsByteArray();
        return JsonPath.read(new String(body, StandardCharsets.UTF_8), "$.items[*].name");
    }

    private UUID createCategory(String name, UUID parent) {
        UUID id = UUID.randomUUID();
        db.sql("INSERT INTO category (id, parent_id, name, slug, status) VALUES (?, ?, ?, ?, 'ACTIVE')")
                .params(id, parent, name, name)
                .update();
        return id;
    }

    /** Active, and one minute newer than the one before. */
    private UUID create(String name, String description, UUID category, long price) {
        UUID id = UUID.randomUUID();
        db.sql("""
                   INSERT INTO product (id, seller_id, category_id, sku, name, description, price_cents, currency,
                                        status, created_at)
                   VALUES (?, '00000000-0000-4000-8000-000000000000', ?, ?, ?, ?, ?, 'EUR',
                           'ACTIVE', now() + ? * INTERVAL '1 minute')
                   """)
                .params(id, category, id.toString(), name, description, price, created++)
                .update();
        return id;
    }

    private void setStock(UUID product, int onHand, int reserved) {
        db.sql("INSERT INTO stock (product_id, on_hand, reserved) VALUES (?, ?, ?)")
                .params(product, onHand, reserved)
                .update();
    }

    private void addRating(UUID product, int sum, int reviews) {
        db.sql("INSERT INTO product_rating (product_id, rating_sum, review_count) VALUES (?, ?, ?)")
                .params(product, sum, reviews)
                .update();
    }

    private void addImage(UUID product, String key, int position) {
        db.sql("""
                   INSERT INTO product_image (id, product_id, object_key, content_type, size_bytes, position)
                   VALUES (?, ?, ?, 'image/webp', 1000, ?)
                   """).params(UUID.randomUUID(), product, key, position).update();
    }

    private UUID imageId(String key) {
        return db.sql("SELECT id FROM product_image WHERE object_key = ?")
                .param(key)
                .query(UUID.class)
                .single();
    }
}
