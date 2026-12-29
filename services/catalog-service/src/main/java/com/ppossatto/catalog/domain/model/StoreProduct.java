package com.ppossatto.catalog.domain.model;

import com.ppossatto.catalog.domain.model.ProductDetails.CategoryName;
import com.ppossatto.catalog.domain.model.ProductDetails.Image;
import java.util.List;
import java.util.UUID;

/**
 * An active product, as a customer sees it: without SKU, units in stock or status.
 *
 * @param images in order. The first one is the main image.
 * @param ratingAverage with one decimal. Null while it has no reviews.
 */
public record StoreProduct(
        UUID id,
        String name,
        String description,
        CategoryName category,
        Money price,
        List<Image> images,
        boolean inStock,
        Double ratingAverage,
        int reviewCount) {}
