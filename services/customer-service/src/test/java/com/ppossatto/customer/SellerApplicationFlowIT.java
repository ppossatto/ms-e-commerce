package com.ppossatto.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Object;

/** The application through the API, with a real server (the size limits are of Tomcat), RustFS and Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, StorageTestcontainersConfiguration.class})
class SellerApplicationFlowIT {

    private static final int TEN_MB = 10 * 1024 * 1024;
    private static final String BUCKET = "seller-documents";
    private static final String[] TYPES = {"NIF_CERTIFICATE", "INCORPORATION_DEED", "REPRESENTATIVE_ID"};

    @Autowired
    JdbcClient db;

    @Autowired
    S3Client s3;

    @Value("${local.server.port}")
    int port;

    @Value("${app.storage.s3.endpoint}")
    String storage;

    @MockitoBean
    JwtDecoder jwtDecoder;

    RestClient http = RestClient.builder()
            .requestFactory(new JdkClientHttpRequestFactory())
            .build();
    UUID carla = UUID.randomUUID(); // another one in each test, so the files are also others
    String store = "Acme " + carla;

    @BeforeEach
    void setUp() {
        given(jwtDecoder.decode("carla")).willReturn(token(carla, "customer"));
        given(jwtDecoder.decode("sam")).willReturn(token(UUID.randomUUID(), "customer"));
        given(jwtDecoder.decode("admin")).willReturn(token(UUID.randomUUID(), "admin"));
    }

    @Test
    void aCustomerSendsTheApplication() {
        assertThat(read("carla").<String>read("$.status")).isEqualTo("DRAFT");
        for (String type : TYPES) {
            assertThat(upload(type, pdf(100)).status()).isEqualTo(200);
        }

        Answer sent = submit("B12345674");

        assertThat(sent.status()).isEqualTo(200);
        assertThat(sent.<String>read("$.status")).isEqualTo("SUBMITTED");
        assertThat(sent.<String>read("$.company.phone")).isEqualTo("+34600000000");
        assertThat(sent.<String>read("$.submittedAt")).isNotBlank();
        assertThat(sent.<List<String>>read("$.documents[*].type")).containsExactlyInAnyOrder(TYPES);
        assertThat(db.sql("SELECT applicant_name || ' ' || applicant_email FROM seller_application WHERE seller_id = ?")
                        .param(carla)
                        .query(String.class)
                        .single())
                .isEqualTo("Carla Customer carla@example.com");
    }

    @Test
    void itCannotChangeDuringTheReview() {
        sendWithDocuments();

        assertThat(upload("NIF_CERTIFICATE", pdf(100)).status()).isEqualTo(409);
        assertThat(submit("B12345674").status()).isEqualTo(409);
        assertThat(files()).hasSize(3);
    }

    @Test
    void aRejectedApplicationIsSentAgain() {
        sendWithDocuments();
        db.sql("""
                        UPDATE seller_application SET status = 'REJECTED', rejection_reason = 'Not readable'
                        WHERE seller_id = ?
                        """).param(carla).update();
        assertThat(read("carla").<String>read("$.rejectionReason")).isEqualTo("Not readable");

        assertThat(upload("NIF_CERTIFICATE", pdf(200)).status()).isEqualTo(200);
        Answer again = submit("B12345674");

        assertThat(again.<String>read("$.status")).isEqualTo("SUBMITTED");
        assertThat(again.<Map<String, Object>>read("$")).doesNotContainKey("rejectionReason");
        assertThat(files()).hasSize(3); // the old certificate was deleted
        assertThat(db.sql("SELECT count(*) FROM seller_application_history WHERE seller_id = ?")
                        .param(carla)
                        .query(Long.class)
                        .single())
                .isEqualTo(2);
    }

    @Test
    void rejectsAnIncompleteOrWrongApplication() {
        assertThat(submit("B12345674").status()).isEqualTo(422); // no documents
        assertThat(submit("B12345678").status()).isEqualTo(422);
        assertThat(submit("B1").status()).isEqualTo(400);

        assertThat(read("carla").<String>read("$.status")).isEqualTo("DRAFT");
    }

    @Test
    void theLimitIsTenMegabytes() {
        assertThat(upload("NIF_CERTIFICATE", pdf(TEN_MB)).status()).isEqualTo(200);
        assertThat(upload("NIF_CERTIFICATE", pdf(TEN_MB + 1)).status()).isEqualTo(413);
        assertThat(upload("NIF_CERTIFICATE", pdf(20 * 1024 * 1024)).status()).isEqualTo(413);
        assertThat(files()).hasSize(1);
    }

    @Test
    void theContentDecidesTheTypeNotTheName() {
        assertThat(upload("NIF_CERTIFICATE", "<html/>".getBytes(StandardCharsets.US_ASCII))
                        .status())
                .isEqualTo(422);
        assertThat(upload("OTHER", pdf(100)).status()).isEqualTo(400);
        assertThat(files()).isEmpty();
    }

    @Test
    void nobodyReachesTheDocumentsOfSomeoneElse() {
        upload("NIF_CERTIFICATE", pdf(100));

        assertThat(read("sam").<List<Object>>read("$.documents")).isEmpty();
        assertThat(call(HttpMethod.GET, storage + "/" + BUCKET + "/" + files().getFirst(), null, null)
                        .status())
                .isEqualTo(403);
        assertThat(call(HttpMethod.GET, storage + "/" + BUCKET, null, null).status())
                .isEqualTo(403);
    }

    @Test
    void onlyACustomerCanApply() {
        assertThat(read("admin").status()).isEqualTo(403);
        assertThat(call(HttpMethod.GET, application(), null, null).status()).isEqualTo(401);
    }

    @Test
    void theAdminFindsTheApplication() {
        sendWithDocuments();

        for (String query : List.of("?q=" + carla, "?q=ACME%20" + carla, "?status=SUBMITTED&q=" + carla)) {
            Answer found = review(query);
            assertThat(found.<List<String>>read("$.items[*].id")).containsExactly(carla.toString());
            assertThat(found.<Integer>read("$.totalPages")).isEqualTo(1);
        }
        assertThat(review("?q=b1234567&size=1").<List<String>>read("$.items[*].nif"))
                .containsExactly("B12345674");
        for (String query : List.of("?status=APPROVED&q=" + carla, "?q=%25", "?page=1&q=" + carla)) {
            assertThat(review(query).<List<Object>>read("$.items")).isEmpty();
        }
        assertThat(review("?status=DRAFT").status()).isEqualTo(400);
        assertThat(review("?size=101").status()).isEqualTo(400);
    }

    @Test
    void theAdminReadsTheApplicationAndItsHistory() {
        sendWithDocuments();
        db.sql("""
                        INSERT INTO seller_application_history (seller_id, status, changed_by, reason)
                        VALUES (?, 'REJECTED', gen_random_uuid(), 'Not readable')
                        """).param(carla).update();

        Answer application = review("/" + carla);

        assertThat(application.<String>read("$.applicant.email")).isEqualTo("carla@example.com");
        assertThat(application.<String>read("$.company.storeName")).isEqualTo(store);
        assertThat(application.<List<String>>read("$.documents[*].type")).containsExactlyInAnyOrder(TYPES);
        assertThat(application.<List<String>>read("$.history[*].changedBy")).containsExactly("APPLICANT", "ADMIN");
        assertThat(application.<List<String>>read("$.history[*].reason")).containsExactly("Not readable");
    }

    @Test
    void theAdminDownloadsADocumentWithALink() {
        sendWithDocuments();

        String url = review("/" + carla + "/documents/NIF_CERTIFICATE").read("$.url");
        ResponseEntity<byte[]> file = http.get().uri(URI.create(url)).retrieve().toEntity(byte[].class);

        assertThat(file.getBody()).isEqualTo(pdf(100));
        assertThat(file.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(file.getHeaders().getContentDisposition().isAttachment()).isTrue();
        assertThat(file.getHeaders().getContentDisposition().getFilename()).isEqualTo("document.pdf");
        assertThat(call(HttpMethod.GET, url.replace("attachment", "inline"), null, null)
                        .status())
                .isEqualTo(403);
    }

    @Test
    void aDraftIsOnlyOfItsCustomer() {
        upload("NIF_CERTIFICATE", pdf(100));

        assertThat(review("/" + carla).status()).isEqualTo(404);
        assertThat(review("/" + carla + "/documents/NIF_CERTIFICATE").status()).isEqualTo(404);
    }

    @Test
    void onlyTheAdminReviews() {
        sendWithDocuments();

        for (String path : List.of("", "/" + carla, "/" + carla + "/documents/NIF_CERTIFICATE")) {
            assertThat(call(HttpMethod.GET, applications() + path, "carla", null)
                            .status())
                    .isEqualTo(403);
        }
    }

    private void sendWithDocuments() {
        for (String type : TYPES) {
            upload(type, pdf(100));
        }
        assertThat(submit("B12345674").status()).isEqualTo(200);
    }

    private Answer read(String user) {
        return call(HttpMethod.GET, application(), user, null);
    }

    private Answer review(String path) {
        return call(HttpMethod.GET, applications() + path, "admin", null);
    }

    private Answer submit(String nif) {
        return call(HttpMethod.POST, application(), "carla", """
                {"company": {"legalName": "Acme S.L.", "storeName": "%s", "nif": "%s", "representative": "Laura Martín",
                  "address": {"street": "Alcalá 100", "postalCode": "28009", "city": "Madrid", "province": "Madrid",
                    "country": "ES"},
                  "email": "sales@acme.example", "phone": "+34 600 000 000"},
                 "acceptsTerms": true}
                """.formatted(store, nif));
    }

    private Answer upload(String type, byte[] content) {
        var form = new LinkedMultiValueMap<String, Object>();
        form.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return "document.pdf";
            }
        });
        return http.put()
                .uri(application() + "/documents/" + type)
                .headers(headers -> headers.setBearerAuth("carla"))
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .exchange((_, response) -> new Answer(
                        response.getStatusCode().value(), response.getBody().readAllBytes()));
    }

    private Answer call(HttpMethod method, String uri, String user, String json) {
        var request = http.method(method).uri(URI.create(uri));
        if (user != null) {
            request.headers(headers -> headers.setBearerAuth(user));
        }
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).body(json);
        }
        return request.exchange((_, response) ->
                new Answer(response.getStatusCode().value(), response.getBody().readAllBytes()));
    }

    private String application() {
        return "http://localhost:" + port + "/api/v1/sellers/me/application";
    }

    private String applications() {
        return "http://localhost:" + port + "/api/v1/admin/seller-applications";
    }

    /** The keys of the files of this customer in RustFS. */
    private List<String> files() {
        return s3.listObjectsV2(request -> request.bucket(BUCKET).prefix(carla + "/")).contents().stream()
                .map(S3Object::key)
                .toList();
    }

    private static byte[] pdf(int size) {
        return Arrays.copyOf("%PDF-1.7".getBytes(StandardCharsets.US_ASCII), size);
    }

    private static Jwt token(UUID sub, String role) {
        return Jwt.withTokenValue(sub.toString())
                .header("alg", "none")
                .subject(sub.toString())
                .claim("name", "Carla Customer")
                .claim("email", "carla@example.com")
                .claim("realm_access", Map.of("roles", List.of(role)))
                .build();
    }

    record Answer(int status, byte[] body) {

        <T> T read(String path) {
            return JsonPath.read(new String(body, StandardCharsets.UTF_8), path);
        }
    }
}
