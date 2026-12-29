package com.ppossatto.notifications.config;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.BDDMockito.given;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.ppossatto.grpc.example.v1.CheckSkuRequest;
import com.ppossatto.grpc.example.v1.CheckSkuResponse;
import com.ppossatto.grpc.example.v1.ItemCatalogServiceGrpc;
import com.ppossatto.grpc.example.v1.ItemCatalogServiceGrpc.ItemCatalogServiceImplBase;
import com.ppossatto.notifications.TestcontainersConfiguration;
import com.ppossatto.notifications.domain.model.BusinessRuleException;
import com.ppossatto.notifications.domain.model.DependencyException;
import com.ppossatto.notifications.domain.model.DependencyException.Kind;
import io.grpc.BindableService;
import io.grpc.ManagedChannel;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.grpc.server.lifecycle.GrpcServerStartedEvent;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * A call between two services through the network (ADR 0018): the client asks for its token, sends it, and the
 * server checks its signature and who it is. WireMock plays Keycloak, and this service calls itself.
 *
 * <p>GrpcSecurityIT covers who can call. This one covers the parts that it replaces.
 */
@SpringBootTest(properties = "spring.grpc.server.port=0")
@Import({TestcontainersConfiguration.class, GrpcServerIT.ExampleServer.class})
class GrpcServerIT {

    private static final String METHOD =
            ItemCatalogServiceGrpc.getCheckSkuMethod().getFullMethodName();
    private static final RSAKey KEY = createKey();

    @RegisterExtension
    static WireMockExtension keycloak = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    @Autowired
    GrpcChannelFactory channels;

    @Autowired
    ExampleServer server;

    @MockitoBean
    GrpcAccessRules rules;

    ManagedChannel channel;

    @DynamicPropertySource
    static void useFakeKeycloak(DynamicPropertyRegistry registry) {
        registry.add("KEYCLOAK_ISSUER_URI", () -> keycloak.baseUrl());
        registry.add("KEYCLOAK_JWK_SET_URI", () -> keycloak.baseUrl() + "/certs");
        registry.add("KEYCLOAK_TOKEN_URI", () -> keycloak.baseUrl() + "/token");
    }

    @BeforeEach
    void setUp() {
        keycloak.stubFor(get("/certs").willReturn(okJson(new JWKSet(KEY.toPublicJWK()).toString())));
        keycloak.stubFor(post("/token").willReturn(okJson("""
                {"access_token": "%s", "token_type": "Bearer", "expires_in": 300}
                """.formatted(tokenOf("calling-service")))));
        given(rules.callers()).willReturn(Map.of(METHOD, Set.of("calling-service")));
        channel = channels.createChannel("static://localhost:" + server.port);
    }

    @AfterEach
    void tearDown() {
        channel.shutdownNow();
    }

    @Test
    void theTokenOfTheCallingServiceTravelsInEveryCall() {
        assertThat(call("SKU-1").getExists()).isTrue();

        given(rules.callers()).willReturn(Map.of(METHOD, Set.of("another-service")));

        assertThat(errorOf("SKU-1").getCode()).isEqualTo(Status.Code.PERMISSION_DENIED);
    }

    @ParameterizedTest
    @CsvSource({"dependency, UNAVAILABLE", "business, FAILED_PRECONDITION", "bug, INTERNAL"})
    void theStatusSaysWhatFailedInTheServer(String sku, Status.Code code) {
        assertThat(errorOf(sku).getCode()).isEqualTo(code);
    }

    private CheckSkuResponse call(String sku) {
        return ItemCatalogServiceGrpc.newBlockingStub(channel)
                .checkSku(CheckSkuRequest.newBuilder().setSku(sku).build());
    }

    private Status errorOf(String sku) {
        return catchThrowableOfType(StatusRuntimeException.class, () -> call(sku))
                .getStatus();
    }

    private static String tokenOf(String client) {
        try {
            SignedJWT token = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256)
                            .keyID(KEY.getKeyID())
                            .build(),
                    new JWTClaimsSet.Builder()
                            .issuer(keycloak.baseUrl())
                            .subject("service-account")
                            .claim("azp", client)
                            .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                            .build());
            token.sign(new RSASSASigner(KEY));
            return token.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RSAKey createKey() {
        try {
            return new RSAKeyGenerator(2048).keyID("test").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ExampleServer {

        volatile int port;

        @EventListener
        void started(GrpcServerStartedEvent event) {
            port = event.getPort();
        }

        @Bean
        BindableService exampleService() {
            return new ItemCatalogServiceImplBase() {
                @Override
                public void checkSku(CheckSkuRequest request, StreamObserver<CheckSkuResponse> observer) {
                    switch (request.getSku()) {
                        case "dependency" -> throw new DependencyException("example", Kind.UNAVAILABLE, null);
                        case "business" -> throw new BusinessRuleException("no");
                        case "bug" -> throw new IllegalStateException("bug");
                        default -> {
                            observer.onNext(CheckSkuResponse.newBuilder()
                                    .setExists(true)
                                    .build());
                            observer.onCompleted();
                        }
                    }
                }
            };
        }
    }
}
