package com.ppossatto.notifications.adapter.in.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

import com.ppossatto.notifications.adapter.in.error.ErrorReporter;
import com.ppossatto.notifications.domain.model.BusinessRuleException;
import com.ppossatto.notifications.domain.model.ConflictException;
import com.ppossatto.notifications.domain.model.DependencyException;
import com.ppossatto.notifications.domain.model.DependencyException.Kind;
import com.ppossatto.notifications.domain.model.NotFoundException;
import io.grpc.Status;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;

class ServerErrorGrpcHandlerTest {

    ErrorReporter errors = mock(ErrorReporter.class);
    ServerErrorGrpcHandler handler = new ServerErrorGrpcHandler(errors);

    @ParameterizedTest
    @CsvSource({"UNAVAILABLE, UNAVAILABLE", "TIMEOUT, DEADLINE_EXCEEDED", "INVALID_RESPONSE, INTERNAL"})
    void aDependencyFailureKeepsItsKind(Kind kind, Status.Code code) {
        DependencyException failure = new DependencyException("database", kind, null);
        given(errors.report(failure)).willReturn(Optional.of(failure));

        assertThat(handler.handleException(failure).getStatus().getCode()).isEqualTo(code);
    }

    static Stream<Arguments> businessErrors() {
        return Stream.of(
                Arguments.of(new NotFoundException("Not here"), Status.Code.NOT_FOUND),
                Arguments.of(new ConflictException("Not here"), Status.Code.ABORTED),
                Arguments.of(new BusinessRuleException("Not here"), Status.Code.FAILED_PRECONDITION));
    }

    @ParameterizedTest
    @MethodSource("businessErrors")
    void aBusinessErrorShowsItsMessage(RuntimeException error, Status.Code code) {
        Status status = handler.handleException(error).getStatus();

        assertThat(status.getCode()).isEqualTo(code);
        assertThat(status.getDescription()).isEqualTo("Not here");
        then(errors).shouldHaveNoInteractions();
    }

    @Test
    void aBugIsInternalAndHidesItsMessage() {
        IllegalStateException bug = new IllegalStateException("secret");
        given(errors.report(bug)).willReturn(Optional.empty());

        Status status = handler.handleException(bug).getStatus();

        assertThat(status.getCode()).isEqualTo(Status.Code.INTERNAL);
        assertThat(status.getDescription()).isNull();
    }

    @Test
    void leavesTheStatusOfTheServiceAndTheSecurityErrorsAsTheyAre() {
        assertThat(handler.handleException(Status.NOT_FOUND.asRuntimeException()))
                .isNull();
        assertThat(handler.handleException(new AccessDeniedException("no"))).isNull();
        assertThat(handler.handleException(new BadCredentialsException("no"))).isNull();
    }

    @Test
    void keycloakDownIsNotAWrongToken() {
        AuthenticationServiceException noKeys = new AuthenticationServiceException("no keys");
        DependencyException failure = new DependencyException("keycloak", Kind.UNAVAILABLE, noKeys);
        given(errors.report(noKeys)).willReturn(Optional.of(failure));

        assertThat(handler.handleException(noKeys).getStatus().getCode()).isEqualTo(Status.Code.UNAVAILABLE);
    }
}
