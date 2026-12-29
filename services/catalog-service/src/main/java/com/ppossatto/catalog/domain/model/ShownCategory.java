package com.ppossatto.catalog.domain.model;

import java.util.List;
import java.util.UUID;

/**
 * A category that the store shows. It is kept in the cache as JSON.
 *
 * @param productCount active products, also the ones of the subcategories
 * @param subcategories empty in the second level
 */
public record ShownCategory(UUID id, String name, String slug, long productCount, List<ShownCategory> subcategories) {}
