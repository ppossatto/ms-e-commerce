package com.ppossatto.catalog.domain.port.in;

import java.util.UUID;

public interface ConfirmReservationUseCase {

    /**
     * The order was paid: its units leave the stock.
     *
     * @return false when there was nothing to do: the reservation is already confirmed or released, or does not exist
     */
    boolean confirm(UUID orderId);
}
