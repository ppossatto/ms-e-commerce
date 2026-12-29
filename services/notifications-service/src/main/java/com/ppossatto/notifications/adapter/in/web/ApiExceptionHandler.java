package com.ppossatto.notifications.adapter.in.web;

import com.ppossatto.notifications.adapter.in.error.ErrorReporter;
import com.ppossatto.notifications.domain.model.BusinessRuleException;
import com.ppossatto.notifications.domain.model.ConflictException;
import com.ppossatto.notifications.domain.model.DependencyException;
import com.ppossatto.notifications.domain.model.NotFoundException;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Builds the error responses (ADR 0016). A 5xx says if the error is internal or of a dependency.
 * The business errors are domain exceptions: 404, 409 and 422. Every ProblemDetail carries the traceId.
 */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler implements ResponseBodyAdvice<Object> {

    private final ErrorReporter errors;
    private final Tracer tracer;
    private final boolean exposeDependency;

    ApiExceptionHandler(
            ErrorReporter errors,
            Tracer tracer,
            @Value("${app.errors.expose-dependency:false}") boolean exposeDependency) {
        this.errors = errors;
        this.tracer = tracer;
        this.exposeDependency = exposeDependency;
    }

    /** Spring Security answers these with 401 or 403. */
    @ExceptionHandler({AccessDeniedException.class, AuthenticationException.class})
    void leaveToSpringSecurity(RuntimeException e) {
        throw e;
    }

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail handleNotFound(NotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail handleConflict(ConflictException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(BusinessRuleException.class)
    ProblemDetail handleBusinessRule(BusinessRuleException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
    }

    @ExceptionHandler({Exception.class, AuthenticationServiceException.class})
    ResponseEntity<Object> handleServerError(Exception e, WebRequest request) {
        ProblemDetail problem = errors.report(e).map(this::dependencyProblem).orElseGet(this::internalProblem);
        return super.handleExceptionInternal(
                e, problem, new HttpHeaders(), HttpStatusCode.valueOf(problem.getStatus()), request);
    }

    /** Errors of Spring MVC: 4xx as they are, 5xx like any other server error. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception e, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return status.is5xxServerError()
                ? handleServerError(e, request)
                : super.handleExceptionInternal(e, body, headers, status, request);
    }

    private ProblemDetail dependencyProblem(DependencyException failure) {
        ProblemDetail problem = switch (failure.kind()) {
            case UNAVAILABLE -> problem(HttpStatus.SERVICE_UNAVAILABLE, "Dependency unavailable", "dependency");
            case TIMEOUT -> problem(HttpStatus.GATEWAY_TIMEOUT, "Dependency timeout", "dependency");
            case INVALID_RESPONSE ->
                problem(HttpStatus.BAD_GATEWAY, "Invalid response from a dependency", "dependency");
        };
        if (exposeDependency) {
            problem.setProperty("dependency", failure.dependency());
        }
        return problem;
    }

    private ProblemDetail internalProblem() {
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error", "internal");
    }

    /** Never the message of the exception: it can contain internal data. */
    private static ProblemDetail problem(HttpStatus status, String title, String source) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title);
        problem.setProperty("source", source);
        return problem;
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(
            Object body,
            MethodParameter returnType,
            MediaType contentType,
            Class<? extends HttpMessageConverter<?>> converterType,
            ServerHttpRequest request,
            ServerHttpResponse response) {
        Span span = tracer.currentSpan();
        if (body instanceof ProblemDetail problem && span != null) {
            problem.setProperty("traceId", span.context().traceId());
        }
        return body;
    }
}
