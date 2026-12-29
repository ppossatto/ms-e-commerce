package com.ppossatto.catalog.domain.model;

import java.util.UUID;

/**
 * A change of the stock made by an admin.
 *
 * @param id chosen by the client, the same when it repeats the request
 * @param delta units to add, or to remove when negative
 * @param reason null when there is none
 */
public record StockAdjustment(UUID id, UUID productId, int delta, String reason, UUID adjustedBy) {

    public StockAdjustment {
        if (delta == 0) {
            throw new IllegalArgumentException("delta is 0");
        }
        reason = reason == null || reason.isBlank() ? null : reason.strip();
    }

    /** The same request again. The reason does not count. */
    public boolean repeats(StockAdjustment first) {
        return productId.equals(first.productId) && delta == first.delta;
    }
}
