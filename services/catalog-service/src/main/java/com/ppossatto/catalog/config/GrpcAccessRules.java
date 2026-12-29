package com.ppossatto.catalog.config;

import com.ppossatto.grpc.catalog.v1.StockServiceGrpc;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Which services may call each gRPC method of this service. Any other call is rejected (ADR 0018). */
@Component
class GrpcAccessRules {

    /**
     * Full method name and the Keycloak clients that may call it. Example:
     * Map.of(StockServiceGrpc.getReserveMethod().getFullMethodName(), Set.of("order-service"))
     */
    Map<String, Set<String>> callers() {
        return Map.of(
                StockServiceGrpc.getReserveMethod().getFullMethodName(), Set.of("order-service"),
                StockServiceGrpc.getGetAvailabilityMethod().getFullMethodName(), Set.of("order-service"));
    }
}
