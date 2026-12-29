package com.ppossatto.catalog.domain.port.in;

import com.ppossatto.catalog.domain.model.ProductDetails;
import com.ppossatto.catalog.domain.model.ProductStatus;
import java.util.UUID;

public interface UpdateProductUseCase {

    /** Replaces every field. The stock does not change here. */
    ProductDetails update(UpdateProductCommand command);

    /** @param version the one that the admin read */
    record UpdateProductCommand(
            UUID id,
            UUID categoryId,
            String sku,
            String name,
            String description,
            long priceInCents,
            String currency,
            ProductStatus status,
            long version) {}
}
