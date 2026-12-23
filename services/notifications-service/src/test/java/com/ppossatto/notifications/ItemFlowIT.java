package com.ppossatto.notifications;

import static com.ppossatto.notifications.fake.FakeCatalogServer.BUG_SKU;
import static com.ppossatto.notifications.fake.FakeCatalogServer.TIMEOUT_SKU;
import static com.ppossatto.notifications.fake.FakeCatalogServer.UNAVAILABLE_SKU;
import static com.ppossatto.notifications.fake.FakeCatalogServer.UNKNOWN_SKU;
import static org.assertj.core.api.Assertions.assertThat;

import com.ppossatto.grpc.example.v1.CheckSkuRequest;
import com.ppossatto.notifications.fake.FakeCatalogServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;

/**
 * Integration test: real Postgres (Testcontainers) + catalog service in memory (gRPC).
 * A JSON request comes in, a Protobuf message goes to the catalog, a JSON response goes out.
 *
 * <p>Security filters are not applied: this test covers the adapters, not the access rules.
 */
@SpringBootTest(properties = "spring.grpc.client.channel.catalog.target=in-process:item-flow-it")
@Import({TestcontainersConfiguration.class, FakeCatalogServer.class})
class ItemFlowIT {

    @Autowired
    WebApplicationContext context;

    @Autowired
    FakeCatalogServer catalog;

    MockMvcTester mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcTester.from(context);
        catalog.requests().clear();
    }

    @Test
    void sendsTheSkuToTheCatalogAndPersistsTheItem() {
        MvcTestResult created = createItem("SKU-1");

        assertThat(created).hasStatus(HttpStatus.CREATED);
        assertThat(catalog.requests())
                .containsExactly(CheckSkuRequest.newBuilder().setSku("SKU-1").build());
        String location = created.getResponse().getHeader("Location");
        assertThat(mvc.get().uri(location))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.sku")
                .isEqualTo("SKU-1");
    }

    @Test
    void rejectsAnItemThatIsNotInTheCatalog() {
        assertThat(createItem(UNKNOWN_SKU)).hasStatus(422);
    }

    @ParameterizedTest
    @CsvSource({UNAVAILABLE_SKU + ", 503", TIMEOUT_SKU + ", 504", BUG_SKU + ", 502"})
    void saysThatTheErrorComesFromADependency(String sku, int status) {
        MvcTestResult result = createItem(sku);

        assertThat(result).hasStatus(status);
        assertThat(result).bodyJson().extractingPath("$.source").isEqualTo("dependency");
        assertThat(result).bodyJson().doesNotHavePath("$.dependency");
    }

    private MvcTestResult createItem(String sku) {
        return mvc.post()
                .uri("/items")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sku\": \"%s\", \"name\": \"Mug\"}".formatted(sku))
                .exchange();
    }
}
