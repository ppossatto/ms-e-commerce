package com.ppossatto.catalog.domain.model;

public enum ProductStatus {
    /** Not in the store yet. */
    DRAFT,
    ACTIVE,
    /** Taken out of the store by an admin (ADR 0011). */
    HIDDEN
}
