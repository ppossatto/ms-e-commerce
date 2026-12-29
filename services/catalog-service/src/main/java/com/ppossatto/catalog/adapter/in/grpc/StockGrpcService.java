package com.ppossatto.catalog.adapter.in.grpc;

import com.google.protobuf.Timestamp;
import com.ppossatto.catalog.domain.port.in.FindAvailabilityUseCase;
import com.ppossatto.catalog.domain.port.in.ReserveStockUseCase;
import com.ppossatto.grpc.catalog.v1.GetAvailabilityRequest;
import com.ppossatto.grpc.catalog.v1.GetAvailabilityResponse;
import com.ppossatto.grpc.catalog.v1.NotEnoughStock;
import com.ppossatto.grpc.catalog.v1.ProductAvailability;
import com.ppossatto.grpc.catalog.v1.ReserveItem;
import com.ppossatto.grpc.catalog.v1.ReserveRequest;
import com.ppossatto.grpc.catalog.v1.ReserveResponse;
import com.ppossatto.grpc.catalog.v1.Reserved;
import com.ppossatto.grpc.catalog.v1.StockServiceGrpc.StockServiceImplBase;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** The contract is in contracts/proto/ppossatto/catalog/v1/stock.proto. ServerErrorGrpcHandler answers the errors. */
@Component
class StockGrpcService extends StockServiceImplBase {

    private static final int MAX_PRODUCTS = 100;

    private final ReserveStockUseCase reserveStock;
    private final FindAvailabilityUseCase findAvailability;

    StockGrpcService(ReserveStockUseCase reserveStock, FindAvailabilityUseCase findAvailability) {
        this.reserveStock = reserveStock;
        this.findAvailability = findAvailability;
    }

    @Override
    public void reserve(ReserveRequest request, StreamObserver<ReserveResponse> observer) {
        ReserveStockUseCase.Result result =
                reserveStock.reserve(uuid(request.getOrderId()), quantities(request.getItemsList()));
        observer.onNext(
                switch (result) {
                    case ReserveStockUseCase.Reserved reserved ->
                        ReserveResponse.newBuilder()
                                .setReserved(Reserved.newBuilder().setExpiresAt(timestamp(reserved.expiresAt())))
                                .build();
                    case ReserveStockUseCase.NotEnoughStock missing ->
                        ReserveResponse.newBuilder()
                                .setNotEnoughStock(
                                        NotEnoughStock.newBuilder().addAllProducts(toProto(missing.products())))
                                .build();
                });
        observer.onCompleted();
    }

    @Override
    public void getAvailability(GetAvailabilityRequest request, StreamObserver<GetAvailabilityResponse> observer) {
        checkSize(request.getProductIdsCount());
        List<UUID> products =
                request.getProductIdsList().stream().map(StockGrpcService::uuid).toList();
        observer.onNext(GetAvailabilityResponse.newBuilder()
                .addAllProducts(toProto(findAvailability.find(products)))
                .build());
        observer.onCompleted();
    }

    private static Map<UUID, Integer> quantities(List<ReserveItem> items) {
        checkSize(items.size());
        Map<UUID, Integer> quantities = new LinkedHashMap<>();
        for (ReserveItem item : items) {
            if (item.getQuantity() < 1) {
                throw invalid("The quantity has to be at least 1");
            }
            if (quantities.put(uuid(item.getProductId()), item.getQuantity()) != null) {
                throw invalid("Repeated product: " + item.getProductId());
            }
        }
        return quantities;
    }

    private static void checkSize(int products) {
        if (products < 1 || products > MAX_PRODUCTS) {
            throw invalid("Between 1 and " + MAX_PRODUCTS + " products");
        }
    }

    private static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw invalid("Not a UUID: " + value);
        }
    }

    private static StatusRuntimeException invalid(String description) {
        return Status.INVALID_ARGUMENT.withDescription(description).asRuntimeException();
    }

    private static List<ProductAvailability> toProto(
            List<com.ppossatto.catalog.domain.model.ProductAvailability> products) {
        return products.stream()
                .map(product -> ProductAvailability.newBuilder()
                        .setProductId(product.productId().toString())
                        .setAvailable(product.available())
                        .build())
                .toList();
    }

    private static Timestamp timestamp(Instant instant) {
        return Timestamp.newBuilder()
                .setSeconds(instant.getEpochSecond())
                .setNanos(instant.getNano())
                .build();
    }
}
