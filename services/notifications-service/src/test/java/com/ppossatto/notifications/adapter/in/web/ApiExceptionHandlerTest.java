package com.ppossatto.notifications.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;

import com.ppossatto.notifications.adapter.in.error.ErrorReporter;
import com.ppossatto.notifications.domain.model.BusinessRuleException;
import com.ppossatto.notifications.domain.model.ConflictException;
import com.ppossatto.notifications.domain.model.DependencyException;
import com.ppossatto.notifications.domain.model.DependencyException.Kind;
import com.ppossatto.notifications.domain.model.NotFoundException;
import io.micrometer.tracing.Tracer;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

class ApiExceptionHandlerTest {

    static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";

    ErrorReporter errors = mock(ErrorReporter.class);
    Tracer tracer = mock(Tracer.class, RETURNS_DEEP_STUBS);

    @ParameterizedTest
    @CsvSource({"UNAVAILABLE, 503", "TIMEOUT, 504", "INVALID_RESPONSE, 502"})
    void aDependencyFailureSaysWhereTheErrorComesFrom(Kind kind, int status) {
        MvcTestResult result = call(new DependencyException("catalog", kind, null), true);

        assertThat(result).hasStatus(status);
        assertThat(result).bodyJson().extractingPath("$.source").isEqualTo("dependency");
        assertThat(result).bodyJson().extractingPath("$.dependency").isEqualTo("catalog");
        assertThat(result).bodyJson().extractingPath("$.traceId").isEqualTo(TRACE_ID);
    }

    @Test
    void theNameOfTheDependencyIsHiddenByDefault() {
        MvcTestResult result = call(new DependencyException("catalog", Kind.UNAVAILABLE, null), false);

        assertThat(result).bodyJson().extractingPath("$.source").isEqualTo("dependency");
        assertThat(result).bodyText().doesNotContain("catalog");
    }

    @Test
    void anUnexpectedErrorIsInternalAndHidesItsMessage() {
        MvcTestResult result = call(new IllegalStateException("secret"), true);

        assertThat(result).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(result).bodyJson().extractingPath("$.source").isEqualTo("internal");
        assertThat(result).bodyJson().extractingPath("$.traceId").isEqualTo(TRACE_ID);
        assertThat(result).bodyText().doesNotContain("secret");
    }

    static Stream<Arguments> businessErrors() {
        return Stream.of(
                Arguments.of(new NotFoundException("Not here"), 404),
                Arguments.of(new ConflictException("Not here"), 409),
                Arguments.of(new BusinessRuleException("Not here"), 422));
    }

    @ParameterizedTest
    @MethodSource("businessErrors")
    void aBusinessErrorShowsItsMessage(RuntimeException error, int status) {
        MvcTestResult result = call(error, true);

        assertThat(result).hasStatus(status);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Not here");
        assertThat(result).bodyJson().extractingPath("$.traceId").isEqualTo(TRACE_ID);
        assertThat(result).bodyText().doesNotContain("source");
        then(errors).shouldHaveNoInteractions();
    }

    @Test
    void aClientErrorAlsoCarriesTheTraceId() {
        MvcTestResult result = mvc(new FailingController(null), false)
                .get()
                .uri("/numbers/abc")
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.traceId").isEqualTo(TRACE_ID);
        assertThat(result).bodyText().doesNotContain("source");
    }

    @Test
    void leavesAccessDeniedToSpringSecurity() {
        assertThat(call(new AccessDeniedException("no"), false))
                .failure()
                .hasStackTraceContaining(AccessDeniedException.class.getName());
    }

    private MvcTestResult call(RuntimeException error, boolean exposeDependency) {
        given(errors.report(error))
                .willReturn(error instanceof DependencyException failure ? Optional.of(failure) : Optional.empty());
        return mvc(new FailingController(error), exposeDependency)
                .get()
                .uri("/fail")
                .exchange();
    }

    private MockMvcTester mvc(FailingController controller, boolean exposeDependency) {
        given(tracer.currentSpan().context().traceId()).willReturn(TRACE_ID);
        return MockMvcTester.create(MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new ApiExceptionHandler(errors, tracer, exposeDependency))
                .build());
    }

    /** Not static on purpose: a static one would be found by the component scan of the "local" profile. */
    @RestController
    class FailingController {

        private final RuntimeException error;

        FailingController(RuntimeException error) {
            this.error = error;
        }

        @GetMapping("/fail")
        ProblemDetail fail() {
            throw error;
        }

        @GetMapping("/numbers/{number}")
        String number(@PathVariable("number") int number) {
            return "number " + number;
        }
    }
}
