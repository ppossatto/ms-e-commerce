package com.ppossatto.catalog.application;

import com.ppossatto.catalog.domain.model.BusinessRuleException;
import com.ppossatto.catalog.domain.model.ProductAvailability;
import com.ppossatto.catalog.domain.model.Reservation;
import com.ppossatto.catalog.domain.model.ReservationStatus;
import com.ppossatto.catalog.domain.model.Stock;
import com.ppossatto.catalog.domain.port.in.CancelReservationUseCase;
import com.ppossatto.catalog.domain.port.in.ConfirmReservationUseCase;
import com.ppossatto.catalog.domain.port.in.FindAvailabilityUseCase;
import com.ppossatto.catalog.domain.port.in.ReleaseExpiredReservationsUseCase;
import com.ppossatto.catalog.domain.port.in.ReserveStockUseCase;
import com.ppossatto.catalog.domain.port.out.ReservationRepository;
import com.ppossatto.catalog.domain.port.out.StockRepository;
import com.ppossatto.catalog.domain.port.out.Transactions;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;

public class ReservationService
        implements ReserveStockUseCase,
                FindAvailabilityUseCase,
                ConfirmReservationUseCase,
                CancelReservationUseCase,
                ReleaseExpiredReservationsUseCase {

    private static final Stock NOTHING = new Stock(0, 0);

    private final StockRepository stocks;
    private final ReservationRepository reservations;
    private final Transactions transactions;
    private final Clock clock;
    private final Times times;

    /**
     * @param reservation how long an order has to be paid. The same as in order-service.
     * @param grace time for order-service to cancel the order before the job releases the units
     */
    public record Times(Duration reservation, Duration grace) {}

    public ReservationService(
            StockRepository stocks,
            ReservationRepository reservations,
            Transactions transactions,
            Clock clock,
            Times times) {
        this.stocks = stocks;
        this.reservations = reservations;
        this.transactions = transactions;
        this.clock = clock;
        this.times = times;
    }

    @Override
    public Result reserve(UUID orderId, Map<UUID, Integer> quantities) {
        return transactions.run(() -> {
            // The lock comes first: a request repeated at the same time waits here, and then finds the first one
            Map<UUID, Stock> available = stocks.lockForSale(quantities.keySet());
            Optional<Reservation> first = reservations.find(orderId);
            if (first.isPresent()) {
                return firstResult(first.get(), quantities);
            }
            List<ProductAvailability> missing = missing(quantities, available);
            if (!missing.isEmpty()) {
                return new NotEnoughStock(missing);
            }
            quantities.forEach((product, quantity) ->
                    stocks.update(product, available.get(product).reserve(quantity)));
            Instant expiresAt = clock.instant().plus(times.reservation()).truncatedTo(ChronoUnit.MILLIS);
            reservations.add(new Reservation(orderId, quantities, ReservationStatus.PENDING, expiresAt));
            return new Reserved(expiresAt);
        });
    }

    private static Result firstResult(Reservation first, Map<UUID, Integer> quantities) {
        if (!first.isFor(quantities)) {
            throw new BusinessRuleException("The order has another reservation");
        }
        return new Reserved(first.expiresAt());
    }

    private static List<ProductAvailability> missing(Map<UUID, Integer> quantities, Map<UUID, Stock> available) {
        return quantities.keySet().stream()
                .map(product -> new ProductAvailability(
                        product, available.getOrDefault(product, NOTHING).available()))
                .filter(product -> product.available() < quantities.get(product.productId()))
                .toList();
    }

    @Override
    public List<ProductAvailability> find(List<UUID> productIds) {
        Map<UUID, Stock> found = stocks.findForSale(new HashSet<>(productIds));
        return productIds.stream()
                .map(product -> new ProductAvailability(
                        product, found.getOrDefault(product, NOTHING).available()))
                .toList();
    }

    /** Only from PENDING: the approval of an order already cancelled is ignored, and payment-service refunds it. */
    @Override
    public boolean confirm(UUID orderId) {
        return transactions.run(() -> {
            Optional<Reservation> pending =
                    reservations.lock(orderId).filter(reservation -> reservation.status() == ReservationStatus.PENDING);
            pending.ifPresent(reservation -> change(reservation, ReservationStatus.CONFIRMED, Stock::sell));
            return pending.isPresent();
        });
    }

    @Override
    public boolean cancel(UUID orderId) {
        return transactions.run(() -> {
            Optional<Reservation> active = reservations
                    .lock(orderId)
                    .filter(reservation -> reservation.status() != ReservationStatus.RELEASED);
            active.ifPresent(reservation -> change(
                    reservation,
                    ReservationStatus.RELEASED,
                    reservation.status() == ReservationStatus.CONFIRMED ? Stock::restock : Stock::release));
            return active.isPresent();
        });
    }

    /** One transaction per reservation, so that the products are locked only for a moment. */
    @Override
    public int releaseExpired() {
        Instant before = clock.instant().minus(times.grace());
        int released = 0;
        while (transactions.run(() -> releaseOne(before))) {
            released++;
        }
        return released;
    }

    private boolean releaseOne(Instant before) {
        Optional<Reservation> expired = reservations.lockExpired(before);
        expired.ifPresent(reservation -> change(reservation, ReservationStatus.RELEASED, Stock::release));
        return expired.isPresent();
    }

    /** Always the reservation first and then its products, so that two changes never wait for each other. */
    private void change(
            Reservation reservation, ReservationStatus status, BiFunction<Stock, Integer, Stock> stockChange) {
        Map<UUID, Stock> locked = stocks.lockAll(reservation.quantities().keySet());
        reservation
                .quantities()
                .forEach((product, quantity) ->
                        stocks.update(product, stockChange.apply(locked.get(product), quantity)));
        reservations.changeStatus(reservation.orderId(), status);
    }
}
