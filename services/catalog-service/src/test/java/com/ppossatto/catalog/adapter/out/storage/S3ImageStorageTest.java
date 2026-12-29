package com.ppossatto.catalog.adapter.out.storage;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import com.ppossatto.catalog.config.StorageConfig;
import com.ppossatto.catalog.domain.model.DependencyException;
import com.ppossatto.catalog.domain.model.DependencyException.Kind;
import com.ppossatto.catalog.domain.model.ImageFile;
import com.ppossatto.catalog.domain.model.ImageType;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import software.amazon.awssdk.services.s3.model.S3Exception;

/** The errors of the storage. ProductImageFlowIT covers what works, with a real RustFS. */
@WireMockTest
class S3ImageStorageTest {

    static final String KEY = "products/1/2.png";

    SimpleMeterRegistry metrics = new SimpleMeterRegistry();
    S3ImageStorage storage;
    WireMockRuntimeInfo rustFs;

    @BeforeEach
    void setUp(WireMockRuntimeInfo wireMock) {
        rustFs = wireMock;
        storage = storageAt(wireMock.getHttpBaseUrl());
    }

    @Test
    void sendsTheTypeAndLetsTheBrowserKeepTheFile() {
        answer(aResponse().withStatus(200));

        store();

        rustFs.getWireMock()
                .verifyThat(putRequestedFor(urlPathEqualTo("/catalog/" + KEY))
                        .withHeader("Content-Type", equalTo("image/png"))
                        .withHeader("Cache-Control", equalTo("public, max-age=31536000, immutable")));
    }

    @ParameterizedTest
    @CsvSource({"503, UNAVAILABLE", "500, INVALID_RESPONSE"})
    void anErrorOfTheStorageIsOfTheDependency(int status, Kind kind) {
        answer(aResponse().withStatus(status));

        assertThat(failure().kind()).isEqualTo(kind);
    }

    @Test
    void anAnswerThatTakesTooLongIsATimeout() {
        answer(aResponse().withStatus(200).withFixedDelay(3_000));

        assertThat(failure().kind()).isEqualTo(Kind.TIMEOUT);
    }

    @Test
    void noConnectionIsUnavailable() {
        storage = storageAt("http://localhost:1");

        assertThat(failure().kind()).isEqualTo(Kind.UNAVAILABLE);
    }

    @ParameterizedTest
    @CsvSource({"403", "404"}) // wrong secret, wrong bucket
    void aWrongConfigurationIsAnErrorOfOurs(int status) {
        answer(aResponse().withStatus(status));

        assertThatThrownBy(this::store).isInstanceOf(S3Exception.class);
    }

    @Test
    void aFileThatCannotBeDeletedIsOnlyReported() {
        answer(aResponse().withStatus(500));

        storage.delete(KEY);

        assertThat(metrics.get("dependency.errors")
                        .tags("dependency", "storage", "kind", "invalid_response")
                        .counter()
                        .count())
                .isEqualTo(1);
    }

    private S3ImageStorage storageAt(String url) {
        var s3 = new StorageConfig().s3Client(URI.create(url), "test", "test", Duration.ofSeconds(2));
        return new S3ImageStorage(s3, metrics, "catalog");
    }

    private void answer(ResponseDefinitionBuilder response) {
        rustFs.getWireMock().register(any(anyUrl()).willReturn(response));
    }

    private void store() {
        byte[] content = {1, 2, 3};
        storage.store(KEY, ImageType.PNG, new ImageFile(content.length, () -> new ByteArrayInputStream(content)));
    }

    private DependencyException failure() {
        return catchThrowableOfType(DependencyException.class, this::store);
    }
}
