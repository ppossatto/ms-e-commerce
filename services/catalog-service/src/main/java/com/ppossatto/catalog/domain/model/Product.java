package com.ppossatto.catalog.domain.model;

import java.util.Objects;
import java.util.UUID;

public record Product(
        UUID id,
        UUID sellerId,
        UUID categoryId,
        String sku,
        String name,
        String description,
        Money price,
        ProductStatus status,
        long version) {

    /** Owner of the products created by an admin (ADR 0012). The first migration creates it. */
    public static final UUID HOUSE_SELLER = UUID.fromString("00000000-0000-4000-8000-000000000000");

    public Product {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(sellerId, "sellerId");
        Objects.requireNonNull(categoryId, "categoryId");
        Objects.requireNonNull(price, "price");
        Objects.requireNonNull(status, "status");
        sku = sku.strip();
        name = name.strip();
        description = description.strip();
    }

    /** A draft, because an active product needs an image. */
    public static Product draft(
            UUID sellerId, UUID categoryId, String sku, String name, String description, Money price) {
        return new Product(
                UUID.randomUUID(), sellerId, categoryId, sku, name, description, price, ProductStatus.DRAFT, 0);
    }

    /** The seller never changes. */
    public Product change(
            UUID categoryId, String sku, String name, String description, Money price, ProductStatus status) {
        if (this.status == ProductStatus.HIDDEN) {
            throw new BusinessRuleException("A hidden product cannot be changed");
        }
        return new Product(id, sellerId, categoryId, sku, name, description, price, status, version);
    }

    public boolean isActive() {
        return status == ProductStatus.ACTIVE;
    }
}
