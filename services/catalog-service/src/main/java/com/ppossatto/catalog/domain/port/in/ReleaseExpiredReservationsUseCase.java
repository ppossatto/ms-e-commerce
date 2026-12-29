package com.ppossatto.catalog.domain.port.in;

public interface ReleaseExpiredReservationsUseCase {

    /**
     * Safety net: order-service cancels the orders that are not paid, and this one releases what stays expired.
     *
     * @return how many reservations were released
     */
    int releaseExpired();
}
