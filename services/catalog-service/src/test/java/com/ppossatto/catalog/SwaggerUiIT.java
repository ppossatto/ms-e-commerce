package com.ppossatto.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/** Swagger UI opens the contract without login, and only in the "local" profile (ADR 0017). */
class SwaggerUiIT {

    @Nested
    @ActiveProfiles("local")
    @SpringBootTest(
            webEnvironment = WebEnvironment.RANDOM_PORT,
            properties = {
                // The profile is for a service that runs with the local environment. The test has none.
                "spring.grpc.server.port=0",
                "spring.kafka.listener.auto-startup=false",
                "app.storage.s3.access-key=test-access-key",
                "app.storage.s3.secret-key=test-secret-key"
            })
    @Import(TestcontainersConfiguration.class)
    class InTheLocalProfile {

        @LocalServerPort
        int port;

        @Test
        void showsTheContract() throws Exception {
            assertThat(get(port, "/swagger-ui/index.html").statusCode()).isEqualTo(200);
            assertThat(get(port, "/v3/api-docs/swagger-config").body()).contains("/v3/api-docs/catalog-v1.yaml");
            assertThat(get(port, "/v3/api-docs/catalog-v1.yaml").body()).contains("operationId: listProducts");
        }
    }

    @Nested
    @SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
    @Import(TestcontainersConfiguration.class)
    class InAnyOtherProfile {

        @LocalServerPort
        int port;

        @Test
        void doesNotExist() throws Exception {
            assertThat(get(port, "/swagger-ui.html").statusCode()).isEqualTo(404);
            assertThat(get(port, "/swagger-ui/index.html").statusCode()).isEqualTo(404);
            assertThat(get(port, "/v3/api-docs").statusCode()).isEqualTo(404);
        }
    }

    private static HttpResponse<String> get(int port, String path) throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                    .build();
            return client.send(request, BodyHandlers.ofString());
        }
    }
}
