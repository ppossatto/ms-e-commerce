package com.ppossatto.catalog.adapter.in.scheduling;

import com.ppossatto.catalog.adapter.in.error.ErrorReporter;
import com.ppossatto.catalog.domain.port.in.ReleaseExpiredReservationsUseCase;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** It can run in several instances at the same time: each one takes different reservations. */
@Component
class ExpiredReservationsJob {

    private static final Logger LOG = LoggerFactory.getLogger(ExpiredReservationsJob.class);

    private final ReleaseExpiredReservationsUseCase releaseExpired;
    private final ErrorReporter errors;
    private final Counter expired;

    ExpiredReservationsJob(
            ReleaseExpiredReservationsUseCase releaseExpired, ErrorReporter errors, MeterRegistry metrics) {
        this.releaseExpired = releaseExpired;
        this.errors = errors;
        // It exists with 0 from the start: Prometheus does not see the first increase of a new one
        this.expired = metrics.counter("stock.reservations.expired");
    }

    @Scheduled(initialDelayString = "${app.stock.release-interval}", fixedDelayString = "${app.stock.release-interval}")
    void run() {
        try {
            int released = releaseExpired.releaseExpired();
            if (released > 0) {
                // order-service should have cancelled these orders
                expired.increment(released);
                LOG.warn("Released expired reservations: count={}", released);
            }
        } catch (RuntimeException e) {
            errors.report(e); // and it tries again in the next run
        }
    }
}
