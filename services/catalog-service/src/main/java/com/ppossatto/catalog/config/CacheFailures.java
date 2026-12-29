package com.ppossatto.catalog.config;

import com.ppossatto.catalog.adapter.in.error.ErrorReporter;
import com.ppossatto.catalog.domain.model.DependencyException;
import com.ppossatto.catalog.domain.model.DependencyException.Kind;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.serializer.SerializationException;

/**
 * Hides the failures of the cache from the request (ADR 0019). All of them count in the metric, which has an alert.
 * The log has one line per minute: without Valkey, every request fails twice.
 */
class CacheFailures implements CacheErrorHandler {

    private static final Logger LOG = LoggerFactory.getLogger(CacheFailures.class);
    private static final Duration LOG_INTERVAL = Duration.ofMinutes(1);

    private final ErrorReporter errors;
    private final AtomicReference<Instant> lastLog = new AtomicReference<>(Instant.EPOCH);

    CacheFailures(ErrorReporter errors) {
        this.errors = errors;
    }

    @Override
    public void handleCacheGetError(RuntimeException e, Cache cache, Object key) {
        report(e);
    }

    @Override
    public void handleCachePutError(RuntimeException e, Cache cache, Object key, Object value) {
        report(e);
    }

    @Override
    public void handleCacheEvictError(RuntimeException e, Cache cache, Object key) {
        report(e);
    }

    @Override
    public void handleCacheClearError(RuntimeException e, Cache cache) {
        report(e);
    }

    private void report(RuntimeException e) {
        Kind kind = switch (e) {
            case QueryTimeoutException _ -> Kind.TIMEOUT;
            case SerializationException _ -> Kind.INVALID_RESPONSE; // written by a version with another format
            default -> Kind.UNAVAILABLE;
        };
        errors.count(new DependencyException("cache", kind, e));

        Instant now = Instant.now();
        Instant last = lastLog.get();
        if (last.plus(LOG_INTERVAL).isBefore(now) && lastLog.compareAndSet(last, now)) {
            String problem = switch (kind) {
                case UNAVAILABLE -> "Cannot connect to Valkey";
                case TIMEOUT -> "Valkey did not answer in time";
                case INVALID_RESPONSE -> "Cannot read the data of Valkey";
            };
            LOG.error(
                    "{}. The data comes from the database. Cause: {}",
                    problem,
                    NestedExceptionUtils.getMostSpecificCause(e).getMessage());
        }
    }
}
