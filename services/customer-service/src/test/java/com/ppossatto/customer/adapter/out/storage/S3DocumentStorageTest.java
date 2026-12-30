package com.ppossatto.customer.adapter.out.storage;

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
import com.ppossatto.customer.config.StorageConfig;
import com.ppossatto.customer.domain.model.ApplicationDocument;
import com.ppossatto.customer.domain.model.DependencyException;
import com.ppossatto.customer.domain.model.DependencyException.Kind;
import com.ppossatto.customer.domain.model.DocumentLink;
import com.ppossatto.customer.domain.model.DocumentType;
import com.ppossatto.customer.domain.model.FileType;
import com.ppossatto.customer.domain.model.UploadedFile;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import software.amazon.awssdk.services.s3.model.S3Exception;

/** The errors of the storage. SellerApplicationFlowIT covers what works, with a real RustFS. */
@WireMockTest
class S3DocumentStorageTest {

    static final String KEY = "1/2.png";

    SimpleMeterRegistry metrics = new SimpleMeterRegistry();
    S3DocumentStorage storage;
    WireMockRuntimeInfo rustFs;

    @BeforeEach
    void setUp(WireMockRuntimeInfo wireMock) {
        rustFs = wireMock;
        storage = storageAt(wireMock.getHttpBaseUrl());
    }

    @Test
    void sendsTheTypeAndNobodyKeepsACopy() {
        answer(aResponse().withStatus(200));

        store();

        rustFs.getWireMock()
                .verifyThat(putRequestedFor(urlPathEqualTo("/seller-documents/" + KEY))
                        .withHeader("Content-Type", equalTo("image/png"))
                        .withHeader("Cache-Control", equalTo("no-store")));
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

    @Test
    void theLinkIsForThePublicAddressAndDownloadsTheFile() {
        ApplicationDocument document =
                new ApplicationDocument(DocumentType.REPRESENTATIVE_ID, KEY, "dni\"; inline.png", 3, Instant.EPOCH);

        DocumentLink link = storage.link(document);

        assertThat(link.url())
                .hasScheme("https")
                .hasHost("files.example.com")
                .hasPath("/seller-documents/" + KEY)
                .hasParameter("X-Amz-Expires", "300")
                .hasParameter("X-Amz-SignedHeaders", "host"); // the browser sends no other header
        assertThat(link.url().getQuery()).contains("response-content-disposition=attachment;");
        assertThat(link.expiresAt())
                .isBetween(Instant.now().plusSeconds(240), Instant.now().plusSeconds(300));
    }

    private S3DocumentStorage storageAt(String url) {
        var s3 = new StorageConfig().s3Client(URI.create(url), "test", "test", Duration.ofSeconds(2));
        var presigner = new StorageConfig().s3Presigner(URI.create("https://files.example.com"), "test", "test");
        return new S3DocumentStorage(s3, presigner, metrics, "seller-documents");
    }

    private void answer(ResponseDefinitionBuilder response) {
        rustFs.getWireMock().register(any(anyUrl()).willReturn(response));
    }

    private void store() {
        byte[] content = {1, 2, 3};
        storage.store(
                KEY,
                FileType.PNG,
                new UploadedFile("dni.png", content.length, () -> new ByteArrayInputStream(content)));
    }

    private DependencyException failure() {
        return catchThrowableOfType(DependencyException.class, this::store);
    }
}
