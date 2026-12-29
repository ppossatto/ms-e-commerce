package com.ppossatto.catalog.adapter.in.messaging;

import com.ppossatto.catalog.domain.port.in.CancelReservationUseCase;
import com.ppossatto.catalog.domain.port.in.ConfirmReservationUseCase;
import com.ppossatto.events.order.v1.OrderCancelled;
import com.ppossatto.events.payment.v1.PaymentApproved;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * What happens with an order after its stock is reserved (ADR 0001). An event can arrive twice, and the two topics in
 * any order: the state of the reservation decides, so there is no table of handled events (ADR 0008).
 */
@Component
class OrderEventsListener {

    private static final Logger LOG = LoggerFactory.getLogger(OrderEventsListener.class);

    private final ConfirmReservationUseCase confirmReservation;
    private final CancelReservationUseCase cancelReservation;

    OrderEventsListener(ConfirmReservationUseCase confirmReservation, CancelReservationUseCase cancelReservation) {
        this.confirmReservation = confirmReservation;
        this.cancelReservation = cancelReservation;
    }

    @KafkaListener(topics = "${app.kafka.topics.payment-approved}")
    void on(PaymentApproved event) {
        boolean changed = confirmReservation.confirm(event.getOrderId());
        LOG.info("Payment approved: order={} changed={}", event.getOrderId(), changed);
    }

    @KafkaListener(topics = "${app.kafka.topics.order-cancelled}")
    void on(OrderCancelled event) {
        boolean changed = cancelReservation.cancel(event.getOrderId());
        LOG.info("Order cancelled: order={} changed={}", event.getOrderId(), changed);
    }
}
