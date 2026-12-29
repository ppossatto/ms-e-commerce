package com.ppossatto.catalog.adapter.out.persistence;

import com.ppossatto.catalog.domain.model.Category;
import com.ppossatto.catalog.domain.model.CategoryStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;

@Entity
@Table(name = "category")
class CategoryJpaEntity {

    @Id
    private UUID id;

    private UUID parentId;
    private String name;
    private String slug;
    private String description;

    @Enumerated(EnumType.STRING)
    private CategoryStatus status;

    /** Null until it is saved: this is how Spring Data knows that the category is new. */
    @Version
    private Long version;

    protected CategoryJpaEntity() {}

    CategoryJpaEntity(Category category) {
        this.id = category.id();
        change(category);
    }

    /** The version is not copied: Hibernate increases it. */
    void change(Category category) {
        this.parentId = category.parentId();
        this.name = category.name();
        this.slug = category.slug();
        this.description = category.description();
        this.status = category.status();
    }

    Category toDomain() {
        return new Category(id, parentId, name, slug, description, status, version);
    }
}
