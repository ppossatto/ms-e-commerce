package com.ppossatto.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** The rules that the database keeps by itself, on a real Postgres with the migrations applied. */
@SpringBootTest
@Transactional // every test is rolled back
@Import(TestcontainersConfiguration.class)
class CatalogSchemaIT {

    private static final UUID HOUSE_SELLER = UUID.fromString("00000000-0000-4000-8000-000000000000");
    private static final UUID CATEGORY = UUID.randomUUID();

    @Autowired
    JdbcClient db;

    @BeforeEach
    void createCategory() {
        db.sql("INSERT INTO category (id, name, slug, status) VALUES (?, 'Audio', 'audio', 'ACTIVE')")
                .param(CATEGORY)
                .update();
    }

    @Test
    void theHouseSellerOwnsTheProductsOfTheAdmin() {
        UUID product = createProduct(HOUSE_SELLER, "SKU-1", "Mug", "");

        assertThat(storeNameOf(product)).containsExactly("Store");
    }

    @Test
    void aSellerCanCreateAProductBeforeItsEventArrives() {
        UUID product = createProduct(UUID.randomUUID(), "SKU-1", "Mug", "");

        assertThat(storeNameOf(product)).containsOnlyNulls().hasSize(1);
    }

    @Test
    void theSkuIsUniqueForEachSeller() {
        createProduct(HOUSE_SELLER, "SKU-1", "Mug", "");
        createProduct(UUID.randomUUID(), "SKU-1", "Mug", "");

        assertRejected("uq_product_seller_sku", () -> createProduct(HOUSE_SELLER, "SKU-1", "Other mug", ""));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            ck_category_slug              | UPDATE category SET slug = 'Not a slug'
            ck_category_status            | UPDATE category SET status = 'OTHER'
            ck_category_parent            | UPDATE category SET parent_id = id
            ck_product_category           | UPDATE product SET category_id = NULL
            ck_product_category           | DELETE FROM category
            ck_product_price              | UPDATE product SET price_cents = -1
            ck_product_currency           | UPDATE product SET currency = 'USD'
            ck_product_status             | UPDATE product SET status = 'OTHER'
            ck_product_image_content_type | UPDATE product_image SET content_type = 'image/gif'
            ck_product_image_size         | UPDATE product_image SET size_bytes = 5242881
            ck_product_image_position     | UPDATE product_image SET position = 5
            ck_stock_on_hand              | UPDATE stock SET on_hand = -1, reserved = -1
            ck_stock_reserved             | UPDATE stock SET reserved = on_hand + 1
            ck_product_rating_count       | UPDATE product_rating SET review_count = 0, rating_sum = 0
            ck_product_rating_sum         | UPDATE product_rating SET rating_sum = review_count * 5 + 1
            """)
    void rejectsInvalidValues(String constraint, String update) {
        UUID product = createProduct(HOUSE_SELLER, "SKU-1", "Mug", "");
        createImage(product, 0);
        db.sql("INSERT INTO stock (product_id, on_hand) VALUES (?, 10)")
                .param(product)
                .update();
        db.sql("INSERT INTO product_rating (product_id, rating_sum, review_count) VALUES (?, 9, 2)")
                .param(product)
                .update();

        assertRejected(constraint, () -> db.sql(update).update());
    }

    @Test
    void aDeletedProductDoesNotKeepItsCategoryAlive() {
        UUID product = createProduct(HOUSE_SELLER, "SKU-1", "Mug", "");
        db.sql("UPDATE product SET deleted_at = now()").update();

        db.sql("DELETE FROM category").update();

        assertThat(db.sql("SELECT id FROM product WHERE category_id IS NULL")
                        .query(UUID.class)
                        .list())
                .containsExactly(product);
    }

    @Test
    void twoImagesCanSwapTheirPositions() {
        UUID product = createProduct(HOUSE_SELLER, "SKU-1", "Mug", "");
        createImage(product, 0);
        createImage(product, 1);

        db.sql("UPDATE product_image SET position = 1 - position").update();

        checkDeferredConstraints();
    }

    @Test
    void twoImagesCannotKeepTheSamePosition() {
        UUID product = createProduct(HOUSE_SELLER, "SKU-1", "Mug", "");
        createImage(product, 0);
        createImage(product, 0);

        assertRejected("uq_product_image_position", this::checkDeferredConstraints);
    }

    @ParameterizedTest
    @CsvSource({"headphone", "headphones", "headph:*"})
    void theSearchPutsTheNameBeforeTheDescription(String search) {
        createProduct(HOUSE_SELLER, "SKU-1", "Travel case", "Fits any headphones");
        createProduct(HOUSE_SELLER, "SKU-2", "Wireless headphones", "Black");
        createProduct(HOUSE_SELLER, "SKU-3", "Mug", "White");

        List<String> found = db.sql("""
                                        SELECT name FROM product, to_tsquery('english', ?) query
                                        WHERE search @@ query
                                        ORDER BY ts_rank(search, query) DESC
                                        """).param(search).query(String.class).list();

        assertThat(found).containsExactly("Wireless headphones", "Travel case");
    }

    private UUID createProduct(UUID seller, String sku, String name, String description) {
        UUID id = UUID.randomUUID();
        db.sql("""
                   INSERT INTO product (id, seller_id, category_id, sku, name, description, price_cents, currency, status)
                   VALUES (?, ?, ?, ?, ?, ?, 999, 'EUR', 'ACTIVE')
                   """).params(id, seller, CATEGORY, sku, name, description).update();
        return id;
    }

    private void createImage(UUID product, int position) {
        UUID id = UUID.randomUUID();
        db.sql("""
                   INSERT INTO product_image (id, product_id, object_key, content_type, size_bytes, position)
                   VALUES (?, ?, ?, 'image/webp', 1000, ?)
                   """)
                .params(id, product, "products/" + product + "/" + id + ".webp", position)
                .update();
    }

    private List<String> storeNameOf(UUID product) {
        return db.sql("SELECT s.store_name FROM product p LEFT JOIN seller s ON s.id = p.seller_id WHERE p.id = ?")
                .param(product)
                .query(String.class)
                .list();
    }

    /** What Postgres does when the transaction ends. */
    private void checkDeferredConstraints() {
        db.sql("SET CONSTRAINTS ALL IMMEDIATE").update();
    }

    private static void assertRejected(String constraint, Runnable change) {
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(change::run)
                .withMessageContaining(constraint);
    }
}
