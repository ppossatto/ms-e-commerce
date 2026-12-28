package com.ppossatto.notifications.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.BDDMockito.given;

import com.ppossatto.grpc.example.v1.CheckSkuRequest;
import com.ppossatto.grpc.example.v1.CheckSkuResponse;
import com.ppossatto.grpc.example.v1.ItemCatalogServiceGrpc;
import com.ppossatto.grpc.example.v1.ItemCatalogServiceGrpc.ItemCatalogServiceBlockingStub;
import com.ppossatto.grpc.example.v1.ItemCatalogServiceGrpc.ItemCatalogServiceImplBase;
import com.ppossatto.notifications.TestcontainersConfiguration;
import io.grpc.BindableService;
import io.grpc.ManagedChannel;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.stub.StreamObserver;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.grpc.client.interceptor.security.BearerTokenAuthenticationInterceptor;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Who can call a gRPC server of ours (ADR 0018). The server and its security are the ones of Spring Boot,
 * in memory. Only the check of the signature of the token is replaced.
 */
@SpringBootTest(properties = {"spring.grpc.server.inprocess.name=grpc-security-it", "spring.grpc.server.port=0"})
@Import({TestcontainersConfiguration.class, GrpcSecurityIT.ExampleServer.class})
class GrpcSecurityIT {

    private static final String METHOD =
            ItemCatalogServiceGrpc.getCheckSkuMethod().getFullMethodName();

    @MockitoBean
    JwtDecoder jwtDecoder;

    @MockitoBean
    GrpcAccessRules rules;

    ManagedChannel channel;

    @BeforeEach
    void setUp() {
        channel = InProcessChannelBuilder.forName("grpc-security-it").build();
        given(rules.callers()).willReturn(Map.of(METHOD, Set.of("order-service")));
    }

    @AfterEach
    void tearDown() {
        channel.shutdownNow();
    }

    @Test
    void anAllowedServiceCanCall() {
        given(jwtDecoder.decode("token")).willReturn(tokenOf("order-service"));

        assertThat(call(withToken()).getExists()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"payment-service", "frontend"})
    void anyOtherClientOfTheRealmIsRejected(String client) {
        given(jwtDecoder.decode("token")).willReturn(tokenOf(client));

        assertRejected(withToken(), Status.Code.PERMISSION_DENIED);
    }

    @Test
    void aMethodWithoutARuleIsClosed() {
        given(rules.callers()).willReturn(Map.of());
        given(jwtDecoder.decode("token")).willReturn(tokenOf("order-service"));

        assertRejected(withToken(), Status.Code.PERMISSION_DENIED);
    }

    @Test
    void aCallWithoutTokenIsRejected() {
        assertRejected(ItemCatalogServiceGrpc.newBlockingStub(channel), Status.Code.UNAUTHENTICATED);
    }

    @Test
    void aWrongTokenIsRejected() {
        given(jwtDecoder.decode("token")).willThrow(new BadJwtException("expired"));

        assertRejected(withToken(), Status.Code.UNAUTHENTICATED);
    }

    @Test
    void keycloakDownIsNotAWrongToken() {
        given(jwtDecoder.decode("token")).willThrow(new JwtException("no keys"));

        assertRejected(withToken(), Status.Code.UNAVAILABLE);
    }

    private ItemCatalogServiceBlockingStub withToken() {
        return ItemCatalogServiceGrpc.newBlockingStub(channel)
                .withInterceptors(new BearerTokenAuthenticationInterceptor("token"));
    }

    private static CheckSkuResponse call(ItemCatalogServiceBlockingStub stub) {
        return stub.checkSku(CheckSkuRequest.newBuilder().setSku("SKU-1").build());
    }

    private static void assertRejected(ItemCatalogServiceBlockingStub stub, Status.Code code) {
        StatusRuntimeException error = catchThrowableOfType(StatusRuntimeException.class, () -> call(stub));

        assertThat(error.getStatus().getCode()).isEqualTo(code);
    }

    private static Jwt tokenOf(String client) {
        return Jwt.withTokenValue("token")
                .header("alg", "none")
                .claim("azp", client)
                .build();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ExampleServer {

        @Bean
        BindableService exampleService() {
            return new ItemCatalogServiceImplBase() {
                @Override
                public void checkSku(CheckSkuRequest request, StreamObserver<CheckSkuResponse> observer) {
                    observer.onNext(
                            CheckSkuResponse.newBuilder().setExists(true).build());
                    observer.onCompleted();
                }
            };
        }
    }
}
