package com.ppossatto.notifications.adapter.in.error;

import static org.assertj.core.api.Assertions.assertThat;

import com.ppossatto.notifications.domain.model.DependencyException;
import com.ppossatto.notifications.domain.model.DependencyException.Kind;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.authentication.AuthenticationServiceException;

class ErrorReporterTest {

    SimpleMeterRegistry metrics = new SimpleMeterRegistry();
    ErrorReporter reporter = new ErrorReporter(metrics);

    @Test
    void findsTheDependencyInTheCausesAndCountsIt() {
        DependencyException failure = new DependencyException("catalog", Kind.TIMEOUT, null);

        assertThat(reporter.report(new IllegalStateException(failure))).contains(failure);
        assertThat(metrics.get("dependency.errors")
                        .tags("dependency", "catalog", "kind", "timeout")
                        .counter()
                        .count())
                .isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({"08006, UNAVAILABLE", "53300, UNAVAILABLE", "57P01, UNAVAILABLE", "57014, TIMEOUT"})
    void recognizesADatabaseFailure(String sqlState, Kind kind) {
        assertDependency(new RuntimeException(new SQLException("failed", sqlState)), "database", kind);
    }

    @Test
    void noConnectionFromThePoolIsADatabaseFailure() {
        assertDependency(new SQLTransientConnectionException("timed out"), "database", Kind.UNAVAILABLE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"23505", "42601"}) // broken constraint, wrong SQL
    void aDatabaseThatWorksIsNotADependencyFailure(String sqlState) {
        assertThat(reporter.report(new RuntimeException(new SQLException("failed", sqlState))))
                .isEmpty();
        assertThat(metrics.getMeters()).isEmpty();
    }

    @Test
    void noKeysToCheckTheTokensIsAKeycloakFailure() {
        assertDependency(new AuthenticationServiceException("no keys"), "keycloak", Kind.UNAVAILABLE);
    }

    @Test
    void anythingElseIsInternal() {
        assertThat(reporter.report(new IllegalStateException("bug"))).isEmpty();
    }

    private void assertDependency(Throwable error, String dependency, Kind kind) {
        assertThat(reporter.report(error)).hasValueSatisfying(failure -> {
            assertThat(failure.dependency()).isEqualTo(dependency);
            assertThat(failure.kind()).isEqualTo(kind);
        });
    }
}
