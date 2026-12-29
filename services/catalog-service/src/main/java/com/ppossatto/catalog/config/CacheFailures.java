package com.ppossatto.catalog.config;

import com.ppossatto.catalog.adapter.in.error.ErrorReporter;
import com.ppossatto.catalog.domain.model.DependencyException;
import com.ppossatto.catalog.domain.model.DependencyException.Kind;
import org.springframework.cache.Cache;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.serializer.SerializationException;

/** Counts and logs the failures of the cache like the ones of any other dependency (ADR 0016), and hides them. */
class CacheFailures implements CacheErrorHandler {

    private final ErrorReporter errors;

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
        errors.report(new DependencyException("cache", kind, e));
    }
}
