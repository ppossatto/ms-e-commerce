package com.ppossatto.notifications.domain.port.out;

/** Example dependency on another service, implemented over gRPC. */
public interface CatalogPort {

    boolean exists(String sku);
}
