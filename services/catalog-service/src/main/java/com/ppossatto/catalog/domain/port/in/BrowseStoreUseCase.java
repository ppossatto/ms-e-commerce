package com.ppossatto.catalog.domain.port.in;

import com.ppossatto.catalog.domain.model.Page;
import com.ppossatto.catalog.domain.model.StoreProduct;
import com.ppossatto.catalog.domain.model.StoreSearch;
import java.util.UUID;

/** What a customer sees: only active products. */
public interface BrowseStoreUseCase {

    StoreProduct find(UUID id);

    /** The products have only their main image. */
    Page<StoreProduct> search(StoreSearch search);
}
