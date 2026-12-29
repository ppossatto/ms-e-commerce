package com.ppossatto.catalog.adapter.out.persistence;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;

import com.ppossatto.catalog.domain.model.Category;
import com.ppossatto.catalog.domain.model.CategoryDetails;
import com.ppossatto.catalog.domain.model.CategoryStatus;
import com.ppossatto.catalog.domain.model.ConflictException;
import com.ppossatto.catalog.domain.model.ShownCategory;
import com.ppossatto.catalog.domain.port.out.CategoryRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** JPA to change a category, SQL for the lists: they count products. */
@Component
class CategoryPersistenceAdapter implements CategoryRepository {

    private static final String DETAILS = """
            SELECT c.*, parent.name AS parent_name, parent.slug AS parent_slug,
                   (SELECT count(*) FROM product p WHERE p.category_id = c.id AND p.deleted_at IS NULL) AS product_count
            FROM category c
            LEFT JOIN category parent ON parent.id = c.parent_id
            """;
    // "unicode" puts "Áudio" next to "Audio". The order of the database puts it after "Z".
    private static final String DETAILS_ORDER = """
            ORDER BY COALESCE(parent.name, c.name) COLLATE "unicode", COALESCE(parent.slug, c.slug),
                     c.parent_id IS NOT NULL, c.name COLLATE "unicode", c.slug
            """;

    // A subcategory is shown if it has products and its parent is active. The parent then has products too.
    private static final String SHOWN = """
            WITH active AS (
                SELECT c.id, c.parent_id, c.name, c.slug,
                       (SELECT count(*) FROM product p
                        WHERE p.category_id = c.id AND p.status = 'ACTIVE' AND p.deleted_at IS NULL) AS products
                FROM category c
                WHERE c.status = 'ACTIVE'
            ), counted AS (
                SELECT a.*, a.products + COALESCE(
                           (SELECT sum(sub.products) FROM active sub WHERE sub.parent_id = a.id), 0) AS product_count
                FROM active a
                WHERE a.parent_id IS NULL OR a.parent_id IN (SELECT id FROM active)
            )
            SELECT id, parent_id, name, slug, product_count
            FROM counted
            WHERE product_count > 0
            ORDER BY name COLLATE "unicode", slug
            """;

    private final CategoryJpaRepository jpa;
    private final JdbcClient db;

    CategoryPersistenceAdapter(CategoryJpaRepository jpa, JdbcClient db) {
        this.jpa = jpa;
        this.db = db;
    }

    @Override
    public List<Category> lock(Set<UUID> ids) {
        return ids.isEmpty()
                ? List.of()
                : jpa.lockAll(ids).stream().map(CategoryJpaEntity::toDomain).toList();
    }

    @Override
    public void add(Category category) {
        save(new CategoryJpaEntity(category));
    }

    @Override
    public void update(Category category) {
        CategoryJpaEntity entity = jpa.findById(category.id()).orElseThrow();
        entity.change(category);
        save(entity);
    }

    /** Writes now, to know if the slug is free. */
    private void save(CategoryJpaEntity entity) {
        try {
            jpa.saveAndFlush(entity);
        } catch (DataIntegrityViolationException e) {
            if (String.valueOf(e.getMostSpecificCause().getMessage()).contains("uq_category_slug")) {
                throw new ConflictException(
                        "Slug already in use: " + entity.toDomain().slug());
            }
            throw e;
        }
    }

    @Override
    public void delete(UUID id) {
        jpa.deleteById(id);
        jpa.flush();
    }

    @Override
    public boolean hasSubcategories(UUID id) {
        return jpa.existsByParentId(id);
    }

    @Override
    public boolean hasProducts(UUID id) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM product WHERE category_id = ? AND deleted_at IS NULL)")
                .param(id)
                .query(Boolean.class)
                .single();
    }

    @Override
    public CategoryDetails findDetails(UUID id) {
        return db.sql(DETAILS + "WHERE c.id = ?")
                .param(id)
                .query(CategoryPersistenceAdapter::toDetails)
                .single();
    }

    @Override
    public List<CategoryDetails> findAllDetails() {
        return db.sql(DETAILS + DETAILS_ORDER)
                .query(CategoryPersistenceAdapter::toDetails)
                .list();
    }

    @Override
    public List<ShownCategory> findShown() {
        List<ShownRow> rows = db.sql(SHOWN).query(ShownRow.class).list();
        Map<UUID, List<ShownCategory>> subcategories = rows.stream()
                .filter(row -> row.parentId() != null)
                .collect(groupingBy(ShownRow::parentId, mapping(row -> row.toDomain(List.of()), toList())));
        return rows.stream()
                .filter(row -> row.parentId() == null)
                .map(row -> row.toDomain(subcategories.getOrDefault(row.id(), List.of())))
                .toList();
    }

    private static CategoryDetails toDetails(ResultSet row, int number) throws SQLException {
        Category category = new Category(
                row.getObject("id", UUID.class),
                row.getObject("parent_id", UUID.class),
                row.getString("name"),
                row.getString("slug"),
                row.getString("description"),
                CategoryStatus.valueOf(row.getString("status")),
                row.getLong("version"));
        CategoryDetails.Parent parent = category.parentId() == null
                ? null
                : new CategoryDetails.Parent(row.getString("parent_name"), row.getString("parent_slug"));
        return new CategoryDetails(category, parent, row.getLong("product_count"));
    }

    record ShownRow(UUID id, UUID parentId, String name, String slug, long productCount) {

        ShownCategory toDomain(List<ShownCategory> subcategories) {
            return new ShownCategory(id, name, slug, productCount, subcategories);
        }
    }
}
