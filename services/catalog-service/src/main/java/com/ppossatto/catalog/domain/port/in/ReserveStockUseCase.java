package com.ppossatto.catalog.domain.port.in;

import com.ppossatto.catalog.domain.model.ProductAvailability;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface ReserveStockUseCase {

    /**
     * Reserves all the products or none. The same order with the same products gets its first reservation.
     *
     * @param quantities units of each product, at least one
     */
    Result reserve(UUID orderId, Map<UUID, Integer> quantities);

    sealed interface Result {}

    record Reserved(Instant expiresAt) implements Result {}

    /** @param products only the ones without enough units */
    record NotEnoughStock(List<ProductAvailability> products) implements Result {}
}
