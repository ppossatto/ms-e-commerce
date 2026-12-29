package com.ppossatto.catalog.domain.port.in;

import com.ppossatto.catalog.domain.model.Page;
import com.ppossatto.catalog.domain.model.ProductDetails;
import com.ppossatto.catalog.domain.model.ProductStatus;
import java.util.UUID;

/** What the admin sees: products of any status, without the deleted ones. */
public interface FindProductsUseCase {

    ProductDetails find(UUID id);

    /** Newest first. The products have only their main image. */
    Page<ProductDetails> search(ProductSearch search);

    /**
     * The text, the category and the status can be null.
     *
     * @param text part of the name or the SKU
     * @param categoryId also finds the products of its subcategories
     * @param page from 0
     */
    record ProductSearch(String text, UUID categoryId, ProductStatus status, int page, int size) {}
}
