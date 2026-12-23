package com.ppossatto.notifications.adapter.out.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import com.ppossatto.notifications.domain.model.DependencyException;
import com.ppossatto.notifications.domain.model.DependencyException.Kind;
import io.grpc.Status;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class GrpcErrorsTest {

    @ParameterizedTest
    @CsvSource({
        "UNAVAILABLE, UNAVAILABLE",
        "RESOURCE_EXHAUSTED, UNAVAILABLE",
        "DEADLINE_EXCEEDED, TIMEOUT",
        "INTERNAL, INVALID_RESPONSE",
        "UNKNOWN, INVALID_RESPONSE",
        "DATA_LOSS, INVALID_RESPONSE"
    })
    void theCalledServiceFailed(Status.Code code, Kind kind) {
        assertThat(translate(code)).isInstanceOfSatisfying(DependencyException.class, failure -> {
            assertThat(failure.dependency()).isEqualTo("catalog");
            assertThat(failure.kind()).isEqualTo(kind);
        });
    }

    @ParameterizedTest
    @EnumSource(
            value = Status.Code.class,
            names = {"INVALID_ARGUMENT", "UNAUTHENTICATED", "PERMISSION_DENIED", "UNIMPLEMENTED"})
    void aRejectedCallIsABugOfThisService(Status.Code code) {
        assertThat(translate(code)).isInstanceOf(IllegalStateException.class);
    }

    private static RuntimeException translate(Status.Code code) {
        return GrpcErrors.translate("catalog", code.toStatus().asRuntimeException());
    }
}
