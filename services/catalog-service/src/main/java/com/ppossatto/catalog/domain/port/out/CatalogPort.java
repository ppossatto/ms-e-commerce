package com.ppossatto.catalog.domain.port.out;

/** Example dependency on another service, implemented over gRPC. */
public interface CatalogPort {

    boolean exists(String sku);
}
