package com.ppossatto.notifications.domain.port.out;

/** Example dependency on another service, implemented over gRPC. */
public interface CatalogPort {

    /**
     * @throws com.ppossatto.notifications.domain.model.CatalogUnavailableException if the catalog does not answer
     */
    boolean exists(String sku);
}
