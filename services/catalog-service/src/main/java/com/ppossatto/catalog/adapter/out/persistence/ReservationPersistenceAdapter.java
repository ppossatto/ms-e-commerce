package com.ppossatto.catalog.adapter.out.persistence;

import com.ppossatto.catalog.domain.model.ConflictException;
import com.ppossatto.catalog.domain.model.Reservation;
import com.ppossatto.catalog.domain.model.ReservationStatus;
import com.ppossatto.catalog.domain.port.out.ReservationRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class ReservationPersistenceAdapter implements ReservationRepository {

    private final JdbcClient db;

    ReservationPersistenceAdapter(JdbcClient db) {
        this.db = db;
    }

    @Override
    public Optional<Reservation> find(UUID orderId) {
        return db.sql("SELECT order_id, status, expires_at FROM stock_reservation WHERE order_id = ?")
                .param(orderId)
                .query(Header.class)
                .optional()
                .map(this::withItems);
    }

    @Override
    public Optional<Reservation> lock(UUID orderId) {
        return db.sql("SELECT order_id, status, expires_at FROM stock_reservation WHERE order_id = ? FOR UPDATE")
                .param(orderId)
                .query(Header.class)
                .optional()
                .map(this::withItems);
    }

    @Override
    public void add(Reservation reservation) {
        try {
            db.sql("INSERT INTO stock_reservation (order_id, status, expires_at) VALUES (?, ?, ?)")
                    .params(
                            reservation.orderId(),
                            reservation.status().name(),
                            reservation.expiresAt().atOffset(ZoneOffset.UTC))
                    .update();
        } catch (DuplicateKeyException e) {
            throw new ConflictException("Another request is reserving the stock of this order. Try again.");
        }
        reservation
                .quantities()
                .forEach((product, quantity) -> db.sql(
                                "INSERT INTO stock_reservation_item (order_id, product_id, quantity) VALUES (?, ?, ?)")
                        .params(reservation.orderId(), product, quantity)
                        .update());
    }

    @Override
    public Optional<Reservation> lockExpired(Instant before) {
        return db.sql("""
                          SELECT order_id, status, expires_at FROM stock_reservation
                          WHERE status = 'PENDING' AND expires_at < ?
                          ORDER BY expires_at LIMIT 1
                          FOR UPDATE SKIP LOCKED
                          """)
                .param(before.atOffset(ZoneOffset.UTC))
                .query(Header.class)
                .optional()
                .map(this::withItems);
    }

    @Override
    public void changeStatus(UUID orderId, ReservationStatus status) {
        db.sql("UPDATE stock_reservation SET status = ? WHERE order_id = ?")
                .params(status.name(), orderId)
                .update();
    }

    private Reservation withItems(Header header) {
        Map<UUID, Integer> quantities = new HashMap<>();
        db.sql("SELECT product_id, quantity FROM stock_reservation_item WHERE order_id = ?")
                .param(header.orderId())
                .query(row -> {
                    quantities.put(row.getObject("product_id", UUID.class), row.getInt("quantity"));
                });
        return new Reservation(
                header.orderId(),
                quantities,
                header.status(),
                header.expiresAt().toInstant());
    }

    record Header(UUID orderId, ReservationStatus status, OffsetDateTime expiresAt) {}
}
