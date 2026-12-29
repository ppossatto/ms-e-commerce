package com.ppossatto.catalog.domain.model;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * The units kept for an order.
 *
 * @param quantities units of each product
 */
public record Reservation(UUID orderId, Map<UUID, Integer> quantities, ReservationStatus status, Instant expiresAt) {

    public Reservation {
        quantities = Map.copyOf(quantities);
    }

    /** The same request again. */
    public boolean isFor(Map<UUID, Integer> sameQuantities) {
        return status != ReservationStatus.RELEASED && quantities.equals(sameQuantities);
    }
}
