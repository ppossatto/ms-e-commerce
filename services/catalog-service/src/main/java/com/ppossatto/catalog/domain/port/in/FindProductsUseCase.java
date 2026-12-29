package com.ppossatto.catalog.domain.port.in;

import com.ppossatto.catalog.domain.model.Page;
import com.ppossatto.catalog.domain.model.ProductDetails;
import com.ppossatto.catalog.domain.model.ProductSearch;
import java.util.UUID;

/** What the admin sees: products of any status, without the deleted ones. */
public interface FindProductsUseCase {

    ProductDetails find(UUID id);

    /** Newest first. The products have only their main image. */
    Page<ProductDetails> search(ProductSearch search);
}
