package com.ppossatto.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import jakarta.servlet.Filter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.context.WebApplicationContext;

/** The service starts and works without RustFS. Only the uploads fail. */
@SpringBootTest(properties = "app.storage.s3.endpoint=http://localhost:1") // nobody is there
@Import(TestcontainersConfiguration.class)
class StorageDownIT {

    private static final byte[] JPEG = {(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0};

    @Autowired
    WebApplicationContext context;

    @Autowired
    Filter springSecurityFilterChain;

    @Autowired
    JdbcClient db;

    @MockitoBean
    JwtDecoder jwtDecoder;

    MockMvcTester mvc;
    UUID product = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        mvc = MockMvcTester.from(
                context,
                builder -> builder.addFilters(springSecurityFilterChain).build());
        given(jwtDecoder.decode("admin"))
                .willReturn(Jwt.withTokenValue("admin")
                        .header("alg", "none")
                        .subject("00000000-0000-4000-8000-000000000001")
                        .claim("realm_access", Map.of("roles", List.of("admin")))
                        .build());
        db.sql("TRUNCATE category CASCADE").update();
        UUID category = UUID.randomUUID();
        db.sql("INSERT INTO category (id, name, slug, status) VALUES (?, 'Home', 'home', 'ACTIVE')")
                .param(category)
                .update();
        db.sql("""
                   INSERT INTO product (id, seller_id, category_id, sku, name, description, price_cents, currency, status)
                   VALUES (?, '00000000-0000-4000-8000-000000000000', ?, 'MUG', 'Mug', '', 999, 'EUR', 'DRAFT')
                   """).params(product, category).update();
    }

    @Test
    void anUploadSaysThatADependencyIsDown() {
        assertThat(mvc.post()
                        .uri("/api/v1/admin/products/{id}/images", product)
                        .multipart()
                        .file("file", JPEG)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin"))
                .hasStatus(503)
                .bodyJson()
                .extractingPath("$.source")
                .isEqualTo("dependency");
        assertThat(images()).isZero();
    }

    @Test
    void anImageCanBeDeletedAndItsFileStays() {
        UUID image = UUID.randomUUID();
        db.sql("""
                   INSERT INTO product_image (id, product_id, object_key, content_type, size_bytes, position)
                   VALUES (?, ?, 'products/1/2.webp', 'image/webp', 1000, 0)
                   """).params(image, product).update();

        assertThat(mvc.delete()
                        .uri("/api/v1/admin/products/{id}/images/{image}", product, image)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin"))
                .hasStatus(204);
        assertThat(images()).isZero();
    }

    private long images() {
        return db.sql("SELECT count(*) FROM product_image").query(Long.class).single();
    }
}
