package com.ppossatto.notifications.adapter.in.grpc;

import com.ppossatto.notifications.adapter.in.error.ErrorReporter;
import com.ppossatto.notifications.domain.model.BusinessRuleException;
import com.ppossatto.notifications.domain.model.ConflictException;
import com.ppossatto.notifications.domain.model.DependencyException;
import com.ppossatto.notifications.domain.model.NotFoundException;
import io.grpc.Status;
import io.grpc.StatusException;
import io.grpc.StatusRuntimeException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.grpc.server.exception.GrpcExceptionHandler;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;

/**
 * Status of the errors that leave a gRPC server, so that the calling service can tell a failed dependency
 * from a bug (ADR 0016). Without a gRPC server in the service, nobody calls it.
 *
 * <p>First of all the handlers: the one of Spring Security would answer UNAUTHENTICATED when Keycloak is down.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class ServerErrorGrpcHandler implements GrpcExceptionHandler {

    private final ErrorReporter errors;

    ServerErrorGrpcHandler(ErrorReporter errors) {
        this.errors = errors;
    }

    /** Null leaves the error to the next handler. */
    @Override
    public StatusException handleException(Throwable e) {
        return switch (e) {
            // Chosen by the service itself, for example NOT_FOUND
            case StatusException _, StatusRuntimeException _ -> null;
            case AccessDeniedException _ -> null;
            // The answers of the business. The caller reads their message.
            case NotFoundException business -> answer(Status.NOT_FOUND, business);
            case ConflictException business -> answer(Status.ABORTED, business);
            case BusinessRuleException business -> answer(Status.FAILED_PRECONDITION, business);
            // AuthenticationServiceException is not a wrong token: Keycloak could not be reached to check it
            case AuthenticationException a when !(a instanceof AuthenticationServiceException) -> null;
            default ->
                errors.report(e)
                        .map(ServerErrorGrpcHandler::status)
                        .orElse(Status.INTERNAL)
                        .asException();
        };
    }

    private static StatusException answer(Status status, RuntimeException business) {
        return status.withDescription(business.getMessage()).asException();
    }

    private static Status status(DependencyException failure) {
        return switch (failure.kind()) {
            case UNAVAILABLE -> Status.UNAVAILABLE;
            case TIMEOUT -> Status.DEADLINE_EXCEEDED;
            case INVALID_RESPONSE -> Status.INTERNAL;
        };
    }
}
