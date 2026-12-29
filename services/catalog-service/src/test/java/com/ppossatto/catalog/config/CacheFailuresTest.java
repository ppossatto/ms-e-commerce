package com.ppossatto.catalog.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;

import com.ppossatto.catalog.adapter.in.error.ErrorReporter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.cache.Cache;
import org.springframework.data.redis.RedisConnectionFailureException;

@ExtendWith(OutputCaptureExtension.class)
class CacheFailuresTest {

    ErrorReporter errors = mock(ErrorReporter.class);
    Cache cache = mock(Cache.class);
    CacheFailures failures = new CacheFailures(errors);

    @Test
    void countsEveryFailureButLogsOnlyOne(CapturedOutput output) {
        RuntimeException down = new RedisConnectionFailureException("Connection refused");

        failures.handleCacheGetError(down, cache, "shown");
        failures.handleCachePutError(down, cache, "shown", "value");

        then(errors).should(times(2)).count(any());
        assertThat(output).containsOnlyOnce("Cannot connect to Valkey").contains("Connection refused");
    }
}
