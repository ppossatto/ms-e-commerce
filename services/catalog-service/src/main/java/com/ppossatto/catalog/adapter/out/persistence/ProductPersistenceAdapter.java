package com.ppossatto.catalog.adapter.out.persistence;

import com.ppossatto.catalog.domain.model.BusinessRuleException;
import com.ppossatto.catalog.domain.model.ConflictException;
import com.ppossatto.catalog.domain.model.Money;
import com.ppossatto.catalog.domain.model.Page;
import com.ppossatto.catalog.domain.model.Product;
import com.ppossatto.catalog.domain.model.ProductDetails;
import com.ppossatto.catalog.domain.model.ProductDetails.CategoryName;
import com.ppossatto.catalog.domain.model.ProductDetails.Image;
import com.ppossatto.catalog.domain.model.ProductStatus;
import com.ppossatto.catalog.domain.model.Stock;
import com.ppossatto.catalog.domain.port.in.FindProductsUseCase.ProductSearch;
import com.ppossatto.catalog.domain.port.out.ProductRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Component;

/** JPA to change a product, SQL to read it with its category, stock and images. */
@Component
class ProductPersistenceAdapter implements ProductRepository {

    private static final String COLUMNS = """
            SELECT p.id, p.seller_id, p.category_id, p.sku, p.name, p.description, p.price_cents, p.currency,
                   p.status, p.version, c.name AS category_name, c.slug AS category_slug,
                   COALESCE(s.on_hand, 0) AS on_hand, COALESCE(s.reserved, 0) AS reserved,
                   image.id AS image_id, image.object_key, image.position
            """;

    // With the main image only
    private static final String TABLES = """
            FROM product p
            JOIN category c ON c.id = p.category_id
            LEFT JOIN stock s ON s.product_id = p.id
            LEFT JOIN LATERAL (
                SELECT i.id, i.object_key, i.position FROM product_image i
                WHERE i.product_id = p.id ORDER BY i.position LIMIT 1) image ON TRUE
            WHERE p.deleted_at IS NULL
            """;

    // A filter that is null does not filter
    private static final String FILTERS = """
            AND (CAST(:text AS text) IS NULL OR p.name ILIKE :text OR p.sku ILIKE :text)
            AND (CAST(:category AS uuid) IS NULL OR c.id = :category OR c.parent_id = :category)
            AND (CAST(:status AS text) IS NULL OR p.status = :status)
            """;

    private final ProductJpaRepository products;
    private final StockJpaRepository stocks;
    private final JdbcClient db;

    ProductPersistenceAdapter(ProductJpaRepository products, StockJpaRepository stocks, JdbcClient db) {
        this.products = products;
        this.stocks = stocks;
        this.db = db;
    }

    @Override
    public Optional<Product> lock(UUID id) {
        return products.lock(id).map(ProductJpaEntity::toDomain);
    }

    @Override
    public void add(Product product, int initialStock) {
        save(new ProductJpaEntity(product));
        stocks.saveAndFlush(new StockJpaEntity(product.id(), initialStock));
    }

    @Override
    public void update(Product product) {
        ProductJpaEntity entity = products.findById(product.id()).orElseThrow();
        entity.change(product);
        save(entity);
    }

    /** Writes now, to know if the SKU is free and the category exists. */
    private void save(ProductJpaEntity entity) {
        try {
            products.saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            String message = String.valueOf(e.getMostSpecificCause().getMessage());
            if (message.contains("uq_product_seller_sku")) {
                throw new ConflictException(
                        "SKU already in use: " + entity.toDomain().sku());
            }
            if (message.contains("fk_product_category")) {
                throw new BusinessRuleException("The category does not exist");
            }
            throw e;
        }
    }

    @Override
    public void delete(UUID id) {
        db.sql("UPDATE product SET deleted_at = now(), version = version + 1 WHERE id = ?")
                .param(id)
                .update();
    }

    @Override
    public boolean hasImages(UUID id) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM product_image WHERE product_id = ?)")
                .param(id)
                .query(Boolean.class)
                .single();
    }

    @Override
    public Optional<ProductDetails> findDetails(UUID id) {
        return db.sql(COLUMNS + TABLES + "AND p.id = ?")
                .param(id)
                .query(ProductPersistenceAdapter::toDetails)
                .optional()
                .map(found -> new ProductDetails(found.product(), found.category(), found.stock(), findImages(id)));
    }

    private List<Image> findImages(UUID productId) {
        return db.sql("SELECT id, object_key, position FROM product_image WHERE product_id = ? ORDER BY position")
                .param(productId)
                .query(Image.class)
                .list();
    }

    @Override
    public Page<ProductDetails> search(ProductSearch search) {
        long total = filtered("SELECT count(*) " + TABLES + FILTERS, search)
                .query(Long.class)
                .single();
        List<ProductDetails> items = filtered(
                        COLUMNS + TABLES + FILTERS + "ORDER BY p.created_at DESC, p.id LIMIT :size OFFSET :offset",
                        search)
                .param("size", search.size())
                .param("offset", (long) search.page() * search.size())
                .query(ProductPersistenceAdapter::toDetails)
                .list();
        return new Page<>(items, search.page(), search.size(), total);
    }

    private StatementSpec filtered(String sql, ProductSearch search) {
        return db.sql(sql)
                .param("text", containing(search.text()))
                .param("category", search.categoryId())
                .param(
                        "status",
                        search.status() == null ? null : search.status().name());
    }

    /** The characters % and _ of the user are plain text. */
    private static String containing(String text) {
        return text == null || text.isBlank() ? null : "%" + text.strip().replaceAll("([\\\\%_])", "\\\\$1") + "%";
    }

    private static ProductDetails toDetails(ResultSet row, int number) throws SQLException {
        UUID categoryId = row.getObject("category_id", UUID.class);
        Product product = new Product(
                row.getObject("id", UUID.class),
                row.getObject("seller_id", UUID.class),
                categoryId,
                row.getString("sku"),
                row.getString("name"),
                row.getString("description"),
                new Money(row.getLong("price_cents"), row.getString("currency")),
                ProductStatus.valueOf(row.getString("status")),
                row.getLong("version"));
        UUID imageId = row.getObject("image_id", UUID.class);
        return new ProductDetails(
                product,
                new CategoryName(categoryId, row.getString("category_name"), row.getString("category_slug")),
                new Stock(row.getInt("on_hand"), row.getInt("reserved")),
                imageId == null
                        ? List.of()
                        : List.of(new Image(imageId, row.getString("object_key"), row.getInt("position"))));
    }
}
