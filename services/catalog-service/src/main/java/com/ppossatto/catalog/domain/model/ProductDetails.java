package com.ppossatto.catalog.domain.model;

import java.util.List;
import java.util.UUID;

/**
 * A product with everything around it.
 *
 * @param images in order. The first one is the main image.
 */
public record ProductDetails(Product product, CategoryName category, Stock stock, List<Image> images) {

    public record CategoryName(UUID id, String name, String slug) {}

    /** @param objectKey where the file is in the storage, never the URL (ADR 0003) */
    public record Image(UUID id, String objectKey, int position) {}
}
