package com.ppossatto.notifications.adapter.in.error;

import com.ppossatto.notifications.domain.model.DependencyException;
import com.ppossatto.notifications.domain.model.DependencyException.Kind;
import io.micrometer.core.instrument.MeterRegistry;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.SQLTransientConnectionException;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.stereotype.Component;

/**
 * Decides if an error comes from this service or from a dependency, writes the log line and counts it.
 * Every inbound adapter that answers errors uses it (ADR 0016).
 */
@Component
public class ErrorReporter {

    private static final Logger LOG = LoggerFactory.getLogger(ErrorReporter.class);

    private final MeterRegistry metrics;

    ErrorReporter(MeterRegistry metrics) {
        this.metrics = metrics;
    }

    /**
     * Call it once per failed request.
     *
     * @return the dependency that failed, or empty when the error is internal
     */
    public Optional<DependencyException> report(Throwable error) {
        Optional<DependencyException> failure = findDependency(error);
        failure.ifPresentOrElse(this::reportDependency, () -> LOG.error("Internal error", error));
        return failure;
    }

    /** Only the metric and its alert, without a log line. For a failure that does not stop the request. */
    public void count(DependencyException failure) {
        // No "service" tag: Prometheus adds it to every metric of the service.
        metrics.counter("dependency.errors", "dependency", failure.dependency(), "kind", kindOf(failure))
                .increment();
    }

    private void reportDependency(DependencyException failure) {
        count(failure);
        LOG.warn("Dependency error: dependency={} kind={}", failure.dependency(), kindOf(failure), failure);
    }

    private static String kindOf(DependencyException failure) {
        return failure.kind().name().toLowerCase(Locale.ROOT);
    }

    /** The dependency that failed, or empty when the error is internal. It writes and counts nothing. */
    public static Optional<DependencyException> findDependency(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            switch (cause) {
                case DependencyException failure -> {
                    return Optional.of(failure);
                }
                // Spring Security could not get the keys that check the tokens.
                case AuthenticationServiceException e -> {
                    return Optional.of(new DependencyException("keycloak", Kind.UNAVAILABLE, e));
                }
                // The schema of an event could not be read
                case DeserializationException e
                when isConnectionFailure(e) -> {
                    return Optional.of(new DependencyException("schema-registry", Kind.UNAVAILABLE, e));
                }
                case SQLException e
                when databaseFailure(e) != null -> {
                    return Optional.of(new DependencyException("database", databaseFailure(e), e));
                }
                default -> {}
            }
        }
        return Optional.empty();
    }

    private static boolean isConnectionFailure(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SocketException || cause instanceof UnknownHostException) {
                return true;
            }
        }
        return false;
    }

    /** Null when the database works and the error is ours: wrong SQL, broken constraint... */
    private static Kind databaseFailure(SQLException e) {
        String state = e.getSQLState() == null ? "" : e.getSQLState();
        if (e instanceof SQLTimeoutException || state.equals("57014")) { // query_canceled
            return Kind.TIMEOUT;
        }
        boolean unavailable = e instanceof SQLTransientConnectionException // no connection from the pool in time
                || state.startsWith("08") // connection exception
                || state.startsWith("53") // insufficient resources
                || state.startsWith("57P"); // the server is stopping or starting
        return unavailable ? Kind.UNAVAILABLE : null;
    }
}
