package com.ppossatto.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.ppossatto.catalog.domain.model.Stock;
import com.ppossatto.catalog.domain.port.in.ReserveStockUseCase;
import com.ppossatto.events.order.v1.OrderCancelled;
import com.ppossatto.events.payment.v1.PaymentApproved;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;

/** The events that confirm or release a reservation, with real Kafka, schema registry and Postgres. */
@SpringBootTest(
        properties = {
            "spring.kafka.listener.auto-startup=true",
            // The test publishes the events of other services
            "spring.kafka.properties.apicurio.registry.auto-register=true"
        })
@Import({TestcontainersConfiguration.class, MessagingTestcontainersConfiguration.class})
class StockEventsFlowIT {

    @Autowired
    KafkaTemplate<String, Object> kafka;

    @Autowired
    ReserveStockUseCase reserveStock;

    @Autowired
    JdbcClient db;

    UUID mug;
    UUID order;

    @BeforeEach
    void reserveThreeOfTenUnits() {
        db.sql("TRUNCATE category, stock_reservation CASCADE").update();
        UUID category = UUID.randomUUID();
        db.sql("INSERT INTO category (id, name, slug, status) VALUES (?, 'Home', 'home', 'ACTIVE')")
                .param(category)
                .update();
        mug = UUID.randomUUID();
        db.sql("""
                   INSERT INTO product (id, seller_id, category_id, sku, name, description, price_cents, currency, status)
                   VALUES (?, '00000000-0000-4000-8000-000000000000', ?, 'MUG', 'Mug', '', 999, 'EUR', 'ACTIVE')
                   """).params(mug, category).update();
        db.sql("INSERT INTO stock (product_id, on_hand) VALUES (?, 10)")
                .param(mug)
                .update();
        order = reserve(3);
    }

    @Test
    void aPaidOrderTakesItsUnitsOutOfTheStockOnce() {
        approve(order);
        approve(order);
        waitForTheEvents();

        assertThat(statusOf(order)).isEqualTo("CONFIRMED");
        assertThat(stock()).isEqualTo(new Stock(7, 0));
    }

    @Test
    void cancellingAnUnpaidOrderReleasesItsUnitsOnce() {
        cancel(order);
        cancel(order);
        awaitStatus(order, "RELEASED");
        waitForTheEvents();

        assertThat(stock()).isEqualTo(new Stock(10, 0));
    }

    @Test
    void cancellingAPaidOrderPutsItsUnitsBack() {
        approve(order);
        awaitStatus(order, "CONFIRMED");

        cancel(order);
        awaitStatus(order, "RELEASED");

        assertThat(stock()).isEqualTo(new Stock(10, 0));
    }

    @Test
    void anApprovalThatArrivesAfterTheCancellationIsIgnored() {
        cancel(order);
        awaitStatus(order, "RELEASED");

        approve(order);
        waitForTheEvents();

        assertThat(statusOf(order)).isEqualTo("RELEASED");
        assertThat(stock()).isEqualTo(new Stock(10, 0));
    }

    /**
     * The events of a topic are read in order, so when the ones of another order are done, the previous ones are too.
     * That order ends as it started: its units are reserved, sold and put back.
     */
    private void waitForTheEvents() {
        UUID last = reserve(1);
        approve(last);
        awaitStatus(last, "CONFIRMED");
        cancel(last);
        awaitStatus(last, "RELEASED");
    }

    private UUID reserve(int quantity) {
        UUID id = UUID.randomUUID();
        assertThat(reserveStock.reserve(id, Map.of(mug, quantity))).isInstanceOf(ReserveStockUseCase.Reserved.class);
        return id;
    }

    private void approve(UUID orderId) {
        PaymentApproved event = PaymentApproved.newBuilder()
                .setEventId(UUID.randomUUID())
                .setOccurredAt(now())
                .setOrderId(orderId)
                .build();
        kafka.send("payment.payment-approved.v1", orderId.toString(), event).join();
    }

    private void cancel(UUID orderId) {
        OrderCancelled event = OrderCancelled.newBuilder()
                .setEventId(UUID.randomUUID())
                .setOccurredAt(now())
                .setOrderId(orderId)
                .build();
        kafka.send("order.order-cancelled.v1", orderId.toString(), event).join();
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }

    private void awaitStatus(UUID orderId, String status) {
        await().atMost(Duration.ofSeconds(60))
                .untilAsserted(() -> assertThat(statusOf(orderId)).isEqualTo(status));
    }

    private String statusOf(UUID orderId) {
        return db.sql("SELECT status FROM stock_reservation WHERE order_id = ?")
                .param(orderId)
                .query(String.class)
                .single();
    }

    private Stock stock() {
        return db.sql("SELECT on_hand, reserved FROM stock WHERE product_id = ?")
                .param(mug)
                .query(Stock.class)
                .single();
    }
}
