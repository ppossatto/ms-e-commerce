package com.ppossatto.catalog.domain.port.in;

import com.ppossatto.catalog.domain.model.ProductDetails;
import java.util.UUID;

public interface CreateProductUseCase {

    ProductDetails create(CreateProductCommand command);

    record CreateProductCommand(
            UUID categoryId,
            String sku,
            String name,
            String description,
            long priceInCents,
            String currency,
            int initialStock) {}
}
