package com.ppossatto.catalog.domain.model;

import java.util.UUID;

/**
 * What the admin looks for. The text, the category and the status can be null.
 *
 * @param text part of the name or the SKU
 * @param categoryId also finds the products of its subcategories
 * @param page from 0
 */
public record ProductSearch(String text, UUID categoryId, ProductStatus status, int page, int size) {}
