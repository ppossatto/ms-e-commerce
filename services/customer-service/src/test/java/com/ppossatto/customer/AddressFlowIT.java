package com.ppossatto.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import jakarta.servlet.Filter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.context.WebApplicationContext;

/** The addresses through the API, with a real Postgres and the access rules. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AddressFlowIT {

    private static final String ADDRESSES = "/api/v1/customers/me/addresses";
    private static final String CARLA = "00000000-0000-4000-8000-000000000002";
    private static final String SAM = "00000000-0000-4000-8000-000000000003";

    @Autowired
    WebApplicationContext context;

    @Autowired
    Filter springSecurityFilterChain;

    @Autowired
    JdbcClient db;

    @MockitoBean
    JwtDecoder jwtDecoder;

    MockMvcTester mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcTester.from(
                context,
                builder -> builder.addFilters(springSecurityFilterChain).build());
        given(jwtDecoder.decode("carla")).willReturn(token(CARLA, "customer"));
        given(jwtDecoder.decode("sam")).willReturn(token(SAM, "customer"));
        given(jwtDecoder.decode("admin")).willReturn(token(UUID.randomUUID().toString(), "admin"));
        db.sql("TRUNCATE customer, address").update();
    }

    @Test
    void theFirstAddressIsTheDefault() {
        assertThat(send(HttpMethod.GET, "", "carla", null)).bodyJson().isStrictlyEqualTo("{\"items\": []}");

        MvcTestResult created = post("carla", "Home", false);

        assertThat(created).hasStatus(201);
        assertThat(created).bodyJson().isLenientlyEqualTo("""
                {"name": "Home", "fullName": "Carla Customer", "phone": "+34600000000", "street": "Calle Mayor 12",
                 "postalCode": "28013", "city": "Madrid", "province": "Madrid", "country": "ES",
                 "isDefault": true, "version": 0}
                """);
        assertThat(created).bodyJson().doesNotHavePath("$.floorDoor");
    }

    @Test
    void thereIsAlwaysOneDefault() {
        create("Home", false);
        String work = create("Work", false);
        create("Beach", true);
        assertNames("Beach", "Work", "Home");

        assertThat(send(HttpMethod.PUT, "/" + work + "/default", "carla", null)).hasStatus(204);
        assertNames("Work", "Beach", "Home");

        assertThat(send(HttpMethod.DELETE, "/" + work, "carla", null)).hasStatus(204);
        assertNames("Beach", "Home");
        assertThat(send(HttpMethod.GET, "", "carla", null))
                .bodyJson()
                .extractingPath("$.items[*].isDefault")
                .asArray()
                .containsExactly(true, false);
    }

    @Test
    void aCustomerWithoutAddressesCanStartAgain() {
        assertThat(send(HttpMethod.DELETE, "/" + create("Home", false), "carla", null))
                .hasStatus(204);
        assertNames();

        assertThat(post("carla", "Work", false))
                .bodyJson()
                .extractingPath("$.isDefault")
                .isEqualTo(true);
    }

    @Test
    void changesAnAddress() {
        create("Home", false);
        String work = create("Work", false);

        MvcTestResult updated = put("carla", work, "Office", 0);

        assertThat(updated).hasStatusOk();
        assertThat(updated)
                .bodyJson()
                .isLenientlyEqualTo("{\"name\": \"Office\", \"isDefault\": false, \"version\": 1}");
        assertThat(put("carla", work, "Other", 0)).hasStatus(409); // the old version
        assertNames("Home", "Office");
    }

    @Test
    void nobodySeesTheAddressesOfSomeoneElse() {
        String home = create("Home", false);

        assertThat(send(HttpMethod.GET, "", "sam", null))
                .bodyJson()
                .extractingPath("$.items")
                .asArray()
                .isEmpty();
        assertThat(put("sam", home, "Mine", 0)).hasStatus(404);
        assertThat(send(HttpMethod.PUT, "/" + home + "/default", "sam", null)).hasStatus(404);
        assertThat(send(HttpMethod.DELETE, "/" + home, "sam", null)).hasStatus(404);
        assertNames("Home");
    }

    @Test
    void twoRequestsAtTheSameTimeRespectTheLimitAndTheDefault() throws Exception {
        List<Callable<Integer>> requests = IntStream.range(0, 10)
                .mapToObj(number -> (Callable<Integer>) () ->
                        post("carla", "Address " + number, true).getResponse().getStatus())
                .toList();
        List<Integer> statuses;
        try (ExecutorService executor = Executors.newFixedThreadPool(5)) {
            statuses =
                    executor.invokeAll(requests).stream().map(Future::resultNow).toList();
        }

        assertThat(statuses).filteredOn(status -> status == 201).hasSize(6);
        assertThat(statuses).filteredOn(status -> status == 422).hasSize(4);
        assertThat(send(HttpMethod.GET, "", "carla", null))
                .bodyJson()
                .extractingPath("$.items[?(@.isDefault == true)]")
                .asArray()
                .hasSize(1);
    }

    @ParameterizedTest
    @CsvSource({
        "name,       ' ',               400",
        "fullName,   '',                400",
        "phone,      600000000,         400",
        "phone,      +34 600,           400",
        "country,    Spain,             400",
        "postalCode, 28013-28013,       400",
        "country,    PT,                422",
        "postalCode, 99999,             422"
    })
    void rejectsInvalidValues(String field, String value, int status) {
        String body = body("Home", "")
                .replaceFirst("\"%s\": \"[^\"]*\"".formatted(field), "\"%s\": \"%s\"".formatted(field, value));

        assertThat(send(HttpMethod.POST, "", "carla", body)).hasStatus(status);
        assertNames();
    }

    @Test
    void onlyCustomersHaveAddresses() {
        assertThat(send(HttpMethod.GET, "", "admin", null)).hasStatus(403);
        assertThat(mvc.get().uri(ADDRESSES)).hasStatus(401);
    }

    private void assertNames(String... names) {
        assertThat(send(HttpMethod.GET, "", "carla", null))
                .bodyJson()
                .extractingPath("$.items[*].name")
                .asArray()
                .containsExactly((Object[]) names);
    }

    /** Returns the id. */
    private String create(String name, boolean makeDefault) {
        assertThat(post("carla", name, makeDefault)).hasStatus(201);
        return db.sql("SELECT id FROM address WHERE name = ?")
                .param(name)
                .query(UUID.class)
                .single()
                .toString();
    }

    private MvcTestResult post(String user, String name, boolean makeDefault) {
        return send(HttpMethod.POST, "", user, body(name, ", \"makeDefault\": " + makeDefault));
    }

    private MvcTestResult put(String user, String id, String name, int version) {
        return send(HttpMethod.PUT, "/" + id, user, body(name, ", \"version\": " + version));
    }

    private static String body(String name, String more) {
        return """
                {"name": "%s", "fullName": "Carla Customer", "phone": "+34 600 000 000", "street": "Calle Mayor 12",
                 "postalCode": "28013", "city": "Madrid", "province": "Madrid", "country": "ES"%s}
                """.formatted(name, more);
    }

    private MvcTestResult send(HttpMethod method, String path, String user, String body) {
        MockMvcTester.MockMvcRequestBuilder request =
                mvc.method(method).uri(ADDRESSES + path).header(HttpHeaders.AUTHORIZATION, "Bearer " + user);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return request.exchange();
    }

    private static Jwt token(String sub, String role) {
        return Jwt.withTokenValue(sub)
                .header("alg", "none")
                .subject(sub)
                .claim("realm_access", Map.of("roles", List.of(role)))
                .build();
    }
}
