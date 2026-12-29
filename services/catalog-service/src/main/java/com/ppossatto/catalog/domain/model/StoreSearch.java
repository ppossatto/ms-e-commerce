package com.ppossatto.catalog.domain.model;

import java.util.List;
import java.util.UUID;

/**
 * What a customer looks for. The text, the prices and the rating can be null.
 *
 * @param text every word has to be in the name or the description. The beginning of a word is enough.
 * @param categoryIds any of them, also with the products of their subcategories. Empty for all the categories.
 * @param minPrice in cents
 * @param maxPrice in cents
 * @param minRating average, from 1 to 5. It leaves out the products without reviews.
 * @param page from 0
 */
public record StoreSearch(
        String text,
        List<UUID> categoryIds,
        Long minPrice,
        Long maxPrice,
        Integer minRating,
        boolean onlyInStock,
        StoreSort sort,
        int page,
        int size) {

    public StoreSearch {
        text = text == null ? "" : text.replace('\0', ' ').strip(); // Postgres does not accept the character 0
        text = text.isEmpty() ? null : text;
        categoryIds = categoryIds == null ? List.of() : List.copyOf(categoryIds);
    }
}
