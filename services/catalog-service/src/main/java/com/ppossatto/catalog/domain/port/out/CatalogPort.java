package com.ppossatto.catalog.domain.port.out;

/** Example dependency on another service, implemented over gRPC. */
public interface CatalogPort {

    /**
     * @throws com.ppossatto.catalog.domain.model.CatalogUnavailableException if the catalog does not answer
     */
    boolean exists(String sku);
}
