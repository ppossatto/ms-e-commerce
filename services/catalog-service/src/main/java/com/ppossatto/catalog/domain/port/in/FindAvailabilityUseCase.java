package com.ppossatto.catalog.domain.port.in;

import com.ppossatto.catalog.domain.model.ProductAvailability;
import java.util.List;
import java.util.UUID;

public interface FindAvailabilityUseCase {

    /** One answer per product, in the same order. */
    List<ProductAvailability> find(List<UUID> productIds);
}
