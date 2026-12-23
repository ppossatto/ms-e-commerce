package com.ppossatto.notifications.adapter.out.grpc;

import com.ppossatto.notifications.domain.model.DependencyException;
import com.ppossatto.notifications.domain.model.DependencyException.Kind;
import io.grpc.StatusRuntimeException;

/** Translates the errors of a gRPC call. Every adapter of this package uses it (ADR 0016). */
final class GrpcErrors {

    private GrpcErrors() {}

    /**
     * @param dependency logical name of the called service
     * @return the exception to throw
     */
    static RuntimeException translate(String dependency, StatusRuntimeException e) {
        return switch (e.getStatus().getCode()) {
            case UNAVAILABLE, RESOURCE_EXHAUSTED -> new DependencyException(dependency, Kind.UNAVAILABLE, e);
            case DEADLINE_EXCEEDED -> new DependencyException(dependency, Kind.TIMEOUT, e);
            case INTERNAL, UNKNOWN, DATA_LOSS -> new DependencyException(dependency, Kind.INVALID_RESPONSE, e);
            // The called service rejected the call (wrong argument, no permission...): the bug is here.
            default -> new IllegalStateException("Call rejected by " + dependency, e);
        };
    }
}
