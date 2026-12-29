package com.ppossatto.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.jayway.jsonpath.JsonPath;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Object;

/** The images through the API, with a real server (the size limits are of Tomcat), RustFS and Postgres. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, StorageTestcontainersConfiguration.class})
class ProductImageFlowIT {

    private static final int FIVE_MB = 5 * 1024 * 1024;

    @Autowired
    JdbcClient db;

    @Autowired
    S3Client s3;

    @Value("${local.server.port}")
    int port;

    @MockitoBean
    JwtDecoder jwtDecoder;

    RestClient http = RestClient.builder()
            .requestFactory(new JdkClientHttpRequestFactory())
            .build();
    UUID product;

    @BeforeEach
    void setUp() {
        given(jwtDecoder.decode("admin")).willReturn(token("admin"));
        given(jwtDecoder.decode("customer")).willReturn(token("customer"));
        db.sql("TRUNCATE category CASCADE").update();
        UUID category = UUID.randomUUID();
        db.sql("INSERT INTO category (id, name, slug, status) VALUES (?, 'Home', 'home', 'ACTIVE')")
                .param(category)
                .update();
        product = UUID.randomUUID();
        db.sql("""
                   INSERT INTO product (id, seller_id, category_id, sku, name, description, price_cents, currency, status)
                   VALUES (?, '00000000-0000-4000-8000-000000000000', ?, 'MUG', 'Mug', '', 999, 'EUR', 'DRAFT')
                   """).params(product, category).update();
    }

    @Test
    void anyoneCanOpenTheUrlOfAnImage() {
        byte[] photo = jpeg(FIVE_MB); // the biggest one

        Answer added = upload(photo);

        assertThat(added.status()).isEqualTo(201);
        assertThat(added.<Integer>read("$.position")).isZero();
        Answer image = call(HttpMethod.GET, added.read("$.url"), null, null);
        assertThat(image.status()).isEqualTo(200);
        assertThat(image.body()).isEqualTo(photo);
        assertThat(image.headers().getContentType()).isEqualTo(MediaType.IMAGE_JPEG);
        assertThat(image.headers().getCacheControl()).contains("immutable");
    }

    @Test
    void nobodyCanListOrChangeTheFilesWithoutTheSecret() {
        String url = upload(jpeg(100)).read("$.url");
        String bucket = url.substring(0, url.indexOf("/products/"));

        assertThat(call(HttpMethod.GET, bucket, null, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.DELETE, url, null, null).status()).isEqualTo(403);
        assertThat(call(HttpMethod.PUT, url, null, "other".getBytes()).status()).isEqualTo(403);
    }

    @Test
    void theContentDecidesTheTypeNotTheName() {
        assertThat(upload("<svg/>".getBytes()).status()).isEqualTo(422);
        assertThat(upload(new byte[0]).status()).isEqualTo(422);
        assertThat(files()).isEmpty();
    }

    @Test
    void rejectsAFileOverFiveMegabytes() {
        Answer overTheLimit = upload(jpeg(FIVE_MB + 1));
        assertThat(overTheLimit.status()).isEqualTo(413);
        assertThat(overTheLimit.<Integer>read("$.status")).isEqualTo(413);

        assertThat(upload(jpeg(6 * 1024 * 1024)).status()).isEqualTo(413);
        assertThat(upload(jpeg(15 * 1024 * 1024)).status()).isEqualTo(413);
        assertThat(files()).isEmpty();
    }

    @Test
    void aProductHasUpToFiveImages() {
        IntStream.range(0, 5)
                .forEach(_ -> assertThat(upload(jpeg(100)).status()).isEqualTo(201));

        assertThat(upload(jpeg(100)).status()).isEqualTo(422);

        assertThat(positions()).containsExactly(0, 1, 2, 3, 4);
        assertThat(files()).hasSize(5);
    }

    @Test
    void onlyOneUploadGetsTheLastPlace() throws Exception {
        IntStream.range(0, 4).forEach(_ -> upload(jpeg(100)));
        Callable<Integer> upload = () -> upload(jpeg(100_000)).status();

        try (ExecutorService threads = Executors.newFixedThreadPool(4)) {
            List<Integer> statuses = threads.invokeAll(List.of(upload, upload, upload, upload)).stream()
                    .map(result -> result.resultNow())
                    .toList();

            assertThat(statuses).containsExactlyInAnyOrder(201, 422, 422, 422);
        }
        assertThat(positions()).containsExactly(0, 1, 2, 3, 4);
        assertThat(files()).hasSize(5); // the others were deleted
    }

    @Test
    void theNextImageTakesThePlaceOfTheMainOne() {
        String main = upload(jpeg(100)).read("$.id");
        String second = upload(jpeg(200)).read("$.id");
        upload(jpeg(300));

        assertThat(delete(main)).isEqualTo(204);

        assertThat(delete(main)).isEqualTo(404);
        assertThat(positions()).containsExactly(0, 1);
        assertThat(db.sql("SELECT id FROM product_image WHERE position = 0")
                        .query(UUID.class)
                        .single())
                .hasToString(second);
        assertThat(files()).hasSize(2).noneMatch(key -> key.contains(main));
    }

    @Test
    void anActiveProductKeepsItsLastImage() {
        String only = upload(jpeg(100)).read("$.id");
        db.sql("UPDATE product SET status = 'ACTIVE'").update();

        assertThat(delete(only)).isEqualTo(422);

        assertThat(files()).hasSize(1);
        assertThat(positions()).containsExactly(0);
    }

    @Test
    void onlyTheAdminChangesTheImages() {
        assertThat(upload("customer", imagesOf(product), jpeg(100)).status()).isEqualTo(403);
        assertThat(call(HttpMethod.DELETE, imagesOf(product) + "/" + UUID.randomUUID(), "customer", null)
                        .status())
                .isEqualTo(403);
        assertThat(upload("admin", imagesOf(UUID.randomUUID()), jpeg(100)).status())
                .isEqualTo(404);
    }

    private Answer upload(byte[] content) {
        return upload("admin", imagesOf(product), content);
    }

    /** The name and the type say PNG, but nobody believes them. */
    private Answer upload(String token, String uri, byte[] content) {
        var form = new LinkedMultiValueMap<String, Object>();
        form.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return "photo.png";
            }
        });
        return http.post()
                .uri(uri)
                .headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .exchange((_, response) -> new Answer(
                        response.getStatusCode().value(),
                        response.getHeaders(),
                        response.getBody().readAllBytes()));
    }

    private int delete(String imageId) {
        return call(HttpMethod.DELETE, imagesOf(product) + "/" + imageId, "admin", null)
                .status();
    }

    private Answer call(HttpMethod method, String uri, String token, byte[] body) {
        var request = http.method(method).uri(uri);
        if (token != null) {
            request.headers(headers -> headers.setBearerAuth(token));
        }
        if (body != null) {
            request.body(body);
        }
        return request.exchange((_, response) -> new Answer(
                response.getStatusCode().value(),
                response.getHeaders(),
                response.getBody().readAllBytes()));
    }

    private String imagesOf(UUID productId) {
        return "http://localhost:" + port + "/api/v1/admin/products/" + productId + "/images";
    }

    private List<Integer> positions() {
        return db.sql("SELECT position FROM product_image ORDER BY position")
                .query(Integer.class)
                .list();
    }

    /** The keys of the files of this product in RustFS. */
    private List<String> files() {
        return s3
                .listObjectsV2(request -> request.bucket("catalog").prefix("products/" + product + "/"))
                .contents()
                .stream()
                .map(S3Object::key)
                .toList();
    }

    private static byte[] jpeg(int size) {
        byte[] content = new byte[size];
        Arrays.fill(content, (byte) 7);
        content[0] = (byte) 0xff;
        content[1] = (byte) 0xd8;
        content[2] = (byte) 0xff;
        return content;
    }

    private static Jwt token(String role) {
        return Jwt.withTokenValue(role)
                .header("alg", "none")
                .subject("00000000-0000-4000-8000-000000000001")
                .claim("realm_access", Map.of("roles", List.of(role)))
                .build();
    }

    record Answer(int status, HttpHeaders headers, byte[] body) {

        <T> T read(String path) {
            return JsonPath.read(new String(body), path);
        }
    }
}
