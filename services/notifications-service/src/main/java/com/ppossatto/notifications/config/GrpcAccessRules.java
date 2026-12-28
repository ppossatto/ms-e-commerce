package com.ppossatto.notifications.config;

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
        return Map.of();
    }
}
