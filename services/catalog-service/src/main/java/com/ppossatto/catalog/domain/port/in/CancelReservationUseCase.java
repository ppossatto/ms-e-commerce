package com.ppossatto.catalog.domain.port.in;

import java.util.UUID;

public interface CancelReservationUseCase {

    /**
     * The order was cancelled: its units can be sold again, also the ones already paid.
     *
     * @return false when there was nothing to do: the reservation is already released, or does not exist
     */
    boolean cancel(UUID orderId);
}
