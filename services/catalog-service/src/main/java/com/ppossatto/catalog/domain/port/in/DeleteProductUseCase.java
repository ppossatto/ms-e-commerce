package com.ppossatto.catalog.domain.port.in;

import java.util.UUID;

public interface DeleteProductUseCase {

    /** It leaves every list, but its SKU stays reserved (ADR 0012). */
    void delete(UUID id);
}
