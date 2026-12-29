package com.ppossatto.catalog.adapter.out.persistence;

import static java.util.stream.Collectors.joining;

import com.ppossatto.catalog.domain.model.Money;
import com.ppossatto.catalog.domain.model.Page;
import com.ppossatto.catalog.domain.model.ProductDetails.CategoryName;
import com.ppossatto.catalog.domain.model.ProductDetails.Image;
import com.ppossatto.catalog.domain.model.StoreProduct;
import com.ppossatto.catalog.domain.model.StoreSearch;
import com.ppossatto.catalog.domain.port.out.StoreProductRepository;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The store only reads, so there is no JPA here. */
@Component
class StoreProductAdapter implements StoreProductRepository {

    private static final String COLUMNS = """
            SELECT p.id, p.name, p.description, p.price_cents, p.currency,
                   c.id AS category_id, c.name AS category_name, c.slug AS category_slug,
                   COALESCE(s.on_hand > s.reserved, FALSE) AS in_stock,
                   round(r.rating_sum::numeric / r.review_count, 1) AS rating_average,
                   COALESCE(r.review_count, 0) AS review_count,
            """ + ProductImages.MAIN_IMAGE_COLUMNS;

    // The indexes of product have the same condition
    private static final String TABLES =
            """
            FROM product p
            JOIN category c ON c.id = p.category_id
            LEFT JOIN stock s ON s.product_id = p.id
            LEFT JOIN product_rating r ON r.product_id = p.id
            """ + ProductImages.JOIN_MAIN_IMAGE + "WHERE p.status = 'ACTIVE' AND p.deleted_at IS NULL ";

    private final JdbcClient db;

    StoreProductAdapter(JdbcClient db) {
        this.db = db;
    }

    @Override
    public Optional<StoreProduct> find(UUID id) {
        List<Image> images = ProductImages.findAll(db, id);
        return db.sql(COLUMNS + TABLES + "AND p.id = ?")
                .param(id)
                .query((row, number) -> toProduct(row, images))
                .optional();
    }

    @Override
    public Page<StoreProduct> search(StoreSearch search) {
        Map<String, Object> params = new HashMap<>();
        String filters = filters(search, params);
        long total = db.sql("SELECT count(*) " + TABLES + filters)
                .params(params)
                .query(Long.class)
                .single();
        List<StoreProduct> items = db.sql(
                        COLUMNS + TABLES + filters + "ORDER BY " + order(search) + " LIMIT :size OFFSET :offset")
                .params(params)
                .param("size", search.size())
                .param("offset", (long) search.page() * search.size())
                .query((row, number) -> toProduct(row, ProductImages.mainImage(row)))
                .list();
        return new Page<>(items, search.page(), search.size(), total);
    }

    /** Only the filters in use, so that Postgres can choose the index. The values are always parameters. */
    private static String filters(StoreSearch search, Map<String, Object> params) {
        StringBuilder sql = new StringBuilder();
        if (search.text() != null) {
            sql.append("AND p.search @@ to_tsquery('english', :text) ");
            params.put("text", everyWord(search.text()));
        }
        if (!search.categoryIds().isEmpty()) {
            sql.append("AND (c.id IN (:categories) OR c.parent_id IN (:categories)) ");
            params.put("categories", search.categoryIds());
        }
        if (search.minPrice() != null) {
            sql.append("AND p.price_cents >= :minPrice ");
            params.put("minPrice", search.minPrice());
        }
        if (search.maxPrice() != null) {
            sql.append("AND p.price_cents <= :maxPrice ");
            params.put("maxPrice", search.maxPrice());
        }
        if (search.minRating() != null) {
            // Rounded like the response: a product that shows 4.0 is found with 4
            sql.append("AND round(r.rating_sum::numeric / r.review_count, 1) >= :minRating ");
            params.put("minRating", search.minRating());
        }
        if (search.onlyInStock()) {
            sql.append("AND s.on_hand > s.reserved ");
        }
        return sql.toString();
    }

    /** The id is always the last one: without it, a product could be in two pages. */
    private static String order(StoreSearch search) {
        String newest = "p.created_at DESC, p.id";
        return switch (search.sort()) {
            case RELEVANCE ->
                search.text() == null ? newest : "ts_rank(p.search, to_tsquery('english', :text)) DESC, " + newest;
            case NEWEST -> newest;
            case PRICE_ASC -> "p.price_cents, p.id";
            case PRICE_DESC -> "p.price_cents DESC, p.id DESC";
            case RATING ->
                "r.rating_sum::numeric / r.review_count DESC NULLS LAST, r.review_count DESC NULLS LAST, " + newest;
        };
    }

    /** "wire head" becomes "'wire':* & 'head':*". Between quotes, nothing of the user is an operator. */
    private static String everyWord(String text) {
        return Stream.of(text.split("\\s+"))
                .map(word -> "'" + word.replace("\\", "\\\\").replace("'", "''") + "':*")
                .collect(joining(" & "));
    }

    private static StoreProduct toProduct(ResultSet row, List<Image> images) throws SQLException {
        BigDecimal rating = row.getBigDecimal("rating_average");
        return new StoreProduct(
                row.getObject("id", UUID.class),
                row.getString("name"),
                row.getString("description"),
                new CategoryName(
                        row.getObject("category_id", UUID.class),
                        row.getString("category_name"),
                        row.getString("category_slug")),
                new Money(row.getLong("price_cents"), row.getString("currency")),
                images,
                row.getBoolean("in_stock"),
                rating == null ? null : rating.doubleValue(),
                row.getInt("review_count"));
    }
}
