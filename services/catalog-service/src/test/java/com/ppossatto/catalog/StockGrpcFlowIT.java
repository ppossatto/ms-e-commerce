package com.ppossatto.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.BDDMockito.given;

import com.ppossatto.catalog.domain.port.in.ReleaseExpiredReservationsUseCase;
import com.ppossatto.grpc.catalog.v1.GetAvailabilityRequest;
import com.ppossatto.grpc.catalog.v1.ProductAvailability;
import com.ppossatto.grpc.catalog.v1.ReserveItem;
import com.ppossatto.grpc.catalog.v1.ReserveRequest;
import com.ppossatto.grpc.catalog.v1.ReserveResponse;
import com.ppossatto.grpc.catalog.v1.ReserveResponse.ResultCase;
import com.ppossatto.grpc.catalog.v1.StockServiceGrpc;
import com.ppossatto.grpc.catalog.v1.StockServiceGrpc.StockServiceBlockingStub;
import io.grpc.ManagedChannel;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.grpc.client.interceptor.security.BearerTokenAuthenticationInterceptor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** The reservations through the gRPC API, with a real Postgres and the access rules. The server is in memory. */
@SpringBootTest(
        properties = {
            "spring.grpc.server.inprocess.name=stock-grpc-flow-it",
            "app.stock.release-interval=1h" // the test runs it
        })
@Import(TestcontainersConfiguration.class)
class StockGrpcFlowIT {

    private static final UUID CATEGORY = UUID.randomUUID();

    @Autowired
    JdbcClient db;

    @Autowired
    ReleaseExpiredReservationsUseCase releaseExpired;

    @MockitoBean
    JwtDecoder jwtDecoder;

    ManagedChannel channel;
    UUID mug;
    UUID cup;

    @BeforeEach
    void setUp() {
        channel = InProcessChannelBuilder.forName("stock-grpc-flow-it").build();
        given(jwtDecoder.decode("order-service")).willReturn(tokenOf("order-service"));
        given(jwtDecoder.decode("payment-service")).willReturn(tokenOf("payment-service"));
        db.sql("TRUNCATE category, stock_reservation CASCADE").update();
        db.sql("INSERT INTO category (id, name, slug, status) VALUES (?, 'Home', 'home', 'ACTIVE')")
                .param(CATEGORY)
                .update();
        mug = createProduct(10);
        cup = createProduct(1);
    }

    @AfterEach
    void tearDown() {
        channel.shutdownNow();
    }

    @Test
    void reservesTheUnitsOfAnOrder() {
        ReserveResponse response = reserve(UUID.randomUUID(), item(mug, 3), item(cup, 1));

        assertThat(Instant.ofEpochSecond(response.getReserved().getExpiresAt().getSeconds()))
                .isCloseTo(Instant.now().plus(15, ChronoUnit.MINUTES), within(1, ChronoUnit.MINUTES));
        assertThat(availabilityOf(mug, cup)).containsExactly(7, 0);
    }

    @Test
    void withoutEnoughUnitsOfOneItemItReservesNothing() {
        ReserveResponse response = reserve(UUID.randomUUID(), item(mug, 3), item(cup, 2));

        assertThat(response.getNotEnoughStock().getProductsList())
                .containsExactly(ProductAvailability.newBuilder()
                        .setProductId(cup.toString())
                        .setAvailable(1)
                        .build());
        assertThat(availabilityOf(mug, cup)).containsExactly(10, 1);
    }

    @Test
    void onlyTheProductsOfTheStoreHaveUnits() {
        db.sql("UPDATE product SET status = 'DRAFT' WHERE id = ?").param(mug).update();
        db.sql("UPDATE product SET deleted_at = now() WHERE id = ?").param(cup).update();
        UUID unknown = UUID.randomUUID();

        assertThat(availabilityOf(mug, unknown, cup)).containsExactly(0, 0, 0);
        assertThat(reserve(UUID.randomUUID(), item(mug, 1), item(unknown, 1), item(cup, 1))
                        .getNotEnoughStock()
                        .getProductsList())
                .hasSize(3);
    }

    @Test
    void theSameRequestReservesOnce() {
        UUID order = UUID.randomUUID();
        ReserveResponse first = reserve(order, item(mug, 3), item(cup, 1));

        assertThat(reserve(order, item(cup, 1), item(mug, 3))).isEqualTo(first);
        assertThat(availabilityOf(mug, cup)).containsExactly(7, 0);
    }

    @Test
    void anOrderHasOnlyOneReservation() {
        UUID order = UUID.randomUUID();
        reserve(order, item(mug, 3));

        assertThat(errorOf(() -> reserve(order, item(mug, 4)))).isEqualTo(Status.Code.FAILED_PRECONDITION);
        assertThat(availabilityOf(mug)).containsExactly(7);
    }

    @Test
    void onlyOneOrderGetsTheLastUnit() throws Exception {
        List<Callable<ReserveResponse>> orders = Stream.generate(UUID::randomUUID)
                .limit(8)
                // In both orders, to check that they do not wait for each other forever
                .map(order -> (Callable<ReserveResponse>) () -> order.hashCode() % 2 == 0
                        ? reserve(order, item(mug, 1), item(cup, 1))
                        : reserve(order, item(cup, 1), item(mug, 1)))
                .toList();

        assertThat(resultsOf(orders)).containsOnlyOnce(ResultCase.RESERVED);
        assertThat(availabilityOf(mug, cup)).containsExactly(9, 0);
    }

    @Test
    void theSameRequestAtTheSameTimeReservesOnce() throws Exception {
        UUID order = UUID.randomUUID();
        Callable<ReserveResponse> request = () -> reserve(order, item(mug, 3));

        assertThat(resultsOf(List.of(request, request, request, request))).containsOnly(ResultCase.RESERVED);
        assertThat(availabilityOf(mug)).containsExactly(7);
    }

    @Test
    void releasesTheReservationsThatStayExpired() {
        UUID order = UUID.randomUUID();
        reserve(order, item(mug, 3), item(cup, 1));

        expire(order, 4); // order-service still has one minute to cancel the order
        assertThat(releaseExpired.releaseExpired()).isZero();

        expire(order, 6);
        db.sql("UPDATE product SET status = 'DRAFT' WHERE id = ?").param(cup).update();
        assertThat(releaseExpired.releaseExpired()).isEqualTo(1);
        assertThat(availabilityOf(mug)).containsExactly(10);
        assertThat(db.sql("SELECT reserved FROM stock").query(Integer.class).list())
                .containsOnly(0);

        assertThat(releaseExpired.releaseExpired()).isZero();
        assertThat(errorOf(() -> reserve(order, item(mug, 3), item(cup, 1))))
                .isEqualTo(Status.Code.FAILED_PRECONDITION);
    }

    static Stream<ReserveRequest> wrongRequests() {
        String id = UUID.randomUUID().toString();
        ReserveItem item =
                ReserveItem.newBuilder().setProductId(id).setQuantity(1).build();
        ReserveRequest order = ReserveRequest.newBuilder().setOrderId(id).build();
        List<ReserveItem> tooMany = Stream.generate(() -> item.toBuilder()
                        .setProductId(UUID.randomUUID().toString())
                        .build())
                .limit(101)
                .toList();
        return Stream.of(
                order,
                order.toBuilder().addItems(item).setOrderId("abc").build(),
                order.toBuilder().addItems(item.toBuilder().setProductId("abc")).build(),
                order.toBuilder().addItems(item.toBuilder().setQuantity(0)).build(),
                order.toBuilder().addItems(item).addItems(item).build(),
                order.toBuilder().addAllItems(tooMany).build());
    }

    @ParameterizedTest
    @MethodSource("wrongRequests")
    void rejectsAWrongRequest(ReserveRequest request) {
        assertThat(errorOf(() -> stub("order-service").reserve(request))).isEqualTo(Status.Code.INVALID_ARGUMENT);
    }

    @Test
    void onlyOrderServiceCanCall() {
        ReserveRequest request = request(UUID.randomUUID(), item(mug, 1));
        GetAvailabilityRequest availability = GetAvailabilityRequest.newBuilder()
                .addProductIds(mug.toString())
                .build();

        assertThat(errorOf(() -> stub("payment-service").reserve(request))).isEqualTo(Status.Code.PERMISSION_DENIED);
        assertThat(errorOf(() -> stub("payment-service").getAvailability(availability)))
                .isEqualTo(Status.Code.PERMISSION_DENIED);
    }

    private StockServiceBlockingStub stub(String caller) {
        return StockServiceGrpc.newBlockingStub(channel)
                .withInterceptors(new BearerTokenAuthenticationInterceptor(caller));
    }

    private ReserveResponse reserve(UUID order, ReserveItem... items) {
        return stub("order-service").reserve(request(order, items));
    }

    private static ReserveRequest request(UUID order, ReserveItem... items) {
        return ReserveRequest.newBuilder()
                .setOrderId(order.toString())
                .addAllItems(List.of(items))
                .build();
    }

    private static ReserveItem item(UUID product, int quantity) {
        return ReserveItem.newBuilder()
                .setProductId(product.toString())
                .setQuantity(quantity)
                .build();
    }

    private List<Integer> availabilityOf(UUID... products) {
        GetAvailabilityRequest request = GetAvailabilityRequest.newBuilder()
                .addAllProductIds(Arrays.stream(products).map(UUID::toString).toList())
                .build();
        return stub("order-service").getAvailability(request).getProductsList().stream()
                .map(ProductAvailability::getAvailable)
                .toList();
    }

    private static List<ResultCase> resultsOf(List<Callable<ReserveResponse>> requests) throws Exception {
        List<ResultCase> results = new ArrayList<>();
        try (ExecutorService threads = Executors.newFixedThreadPool(requests.size())) {
            for (Future<ReserveResponse> response : threads.invokeAll(requests)) {
                results.add(response.get().getResultCase());
            }
        }
        return results;
    }

    private static Status.Code errorOf(Runnable call) {
        return catchThrowableOfType(StatusRuntimeException.class, call::run)
                .getStatus()
                .getCode();
    }

    private void expire(UUID order, int minutesAgo) {
        db.sql("UPDATE stock_reservation SET expires_at = now() - ? * INTERVAL '1 minute' WHERE order_id = ?")
                .params(minutesAgo, order)
                .update();
    }

    private UUID createProduct(int onHand) {
        UUID id = UUID.randomUUID();
        db.sql("""
                   INSERT INTO product (id, seller_id, category_id, sku, name, description, price_cents, currency, status)
                   VALUES (?, '00000000-0000-4000-8000-000000000000', ?, ?, 'Mug', '', 999, 'EUR', 'ACTIVE')
                   """).params(id, CATEGORY, id.toString()).update();
        db.sql("INSERT INTO stock (product_id, on_hand) VALUES (?, ?)")
                .params(id, onHand)
                .update();
        return id;
    }

    private static Jwt tokenOf(String client) {
        return Jwt.withTokenValue(client)
                .header("alg", "none")
                .claim("azp", client)
                .build();
    }
}
