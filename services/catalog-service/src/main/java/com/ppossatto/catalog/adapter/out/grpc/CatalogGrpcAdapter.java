package com.ppossatto.catalog.adapter.out.grpc;

import com.ppossatto.catalog.domain.port.out.CatalogPort;
import com.ppossatto.grpc.example.v1.CheckSkuRequest;
import com.ppossatto.grpc.example.v1.ItemCatalogServiceGrpc.ItemCatalogServiceBlockingStub;
import org.springframework.stereotype.Component;

/** Translates between the domain and the messages generated from contracts/proto. */
@Component
class CatalogGrpcAdapter implements CatalogPort {

    private final ItemCatalogServiceBlockingStub catalog;

    CatalogGrpcAdapter(ItemCatalogServiceBlockingStub catalog) {
        this.catalog = catalog;
    }

    @Override
    public boolean exists(String sku) {
        CheckSkuRequest request = CheckSkuRequest.newBuilder().setSku(sku).build();
        return catalog.checkSku(request).getExists();
    }
}
