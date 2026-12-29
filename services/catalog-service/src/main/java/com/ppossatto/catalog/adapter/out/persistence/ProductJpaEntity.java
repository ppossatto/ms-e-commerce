package com.ppossatto.catalog.adapter.out.persistence;

import com.ppossatto.catalog.domain.model.Money;
import com.ppossatto.catalog.domain.model.Product;
import com.ppossatto.catalog.domain.model.ProductStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Only for products that are not deleted. The database fills the other columns. */
@Entity
@Table(name = "product")
class ProductJpaEntity {

    @Id
    private UUID id;

    private UUID sellerId;
    private UUID categoryId;
    private String sku;
    private String name;
    private String description;
    private long priceCents;

    @Column(length = 3)
    @JdbcTypeCode(SqlTypes.CHAR)
    private String currency;

    @Enumerated(EnumType.STRING)
    private ProductStatus status;

    /** Null until it is saved: this is how Spring Data knows that the product is new. */
    @Version
    private Long version;

    protected ProductJpaEntity() {}

    ProductJpaEntity(Product product) {
        this.id = product.id();
        this.sellerId = product.sellerId();
        change(product);
    }

    /** The version is not copied: Hibernate increases it. */
    void change(Product product) {
        this.categoryId = product.categoryId();
        this.sku = product.sku();
        this.name = product.name();
        this.description = product.description();
        this.priceCents = product.price().amount();
        this.currency = product.price().currency();
        this.status = product.status();
    }

    Product toDomain() {
        return new Product(
                id, sellerId, categoryId, sku, name, description, new Money(priceCents, currency), status, version);
    }
}
