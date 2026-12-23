package com.ppossatto.notifications.adapter.out.grpc;

import com.ppossatto.grpc.example.v1.CheckSkuRequest;
import com.ppossatto.grpc.example.v1.ItemCatalogServiceGrpc.ItemCatalogServiceBlockingStub;
import com.ppossatto.notifications.domain.model.CatalogUnavailableException;
import com.ppossatto.notifications.domain.port.out.CatalogPort;
import io.grpc.StatusRuntimeException;
import org.springframework.stereotype.Component;

/** Translates between the domain and gRPC: messages generated from contracts/proto, and errors. */
@Component
class CatalogGrpcAdapter implements CatalogPort {

    private final ItemCatalogServiceBlockingStub catalog;

    CatalogGrpcAdapter(ItemCatalogServiceBlockingStub catalog) {
        this.catalog = catalog;
    }

    @Override
    public boolean exists(String sku) {
        CheckSkuRequest request = CheckSkuRequest.newBuilder().setSku(sku).build();
        try {
            return catalog.checkSku(request).getExists();
        } catch (StatusRuntimeException e) {
            throw switch (e.getStatus().getCode()) {
                case UNAVAILABLE, DEADLINE_EXCEEDED -> new CatalogUnavailableException(e);
                default -> e; // a bug or a wrong configuration: it must be visible as a 500
            };
        }
    }
}
