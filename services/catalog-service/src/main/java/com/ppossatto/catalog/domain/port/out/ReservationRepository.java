package com.ppossatto.catalog.domain.port.out;

import com.ppossatto.catalog.domain.model.Reservation;
import com.ppossatto.catalog.domain.model.ReservationStatus;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ReservationRepository {

    Optional<Reservation> find(UUID orderId);

    /** The same as find. Nobody else can change it until the transaction ends. */
    Optional<Reservation> lock(UUID orderId);

    /** Throws ConflictException when another request added the reservation of this order at the same moment. */
    void add(Reservation reservation);

    /**
     * One pending reservation that expired before the given moment. Nobody else can change it until the transaction
     * ends. The ones that someone is changing now are left out.
     */
    Optional<Reservation> lockExpired(Instant before);

    void changeStatus(UUID orderId, ReservationStatus status);
}
