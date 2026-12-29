package com.ppossatto.catalog.domain.port.out;

import com.ppossatto.catalog.domain.model.Page;
import com.ppossatto.catalog.domain.model.StoreProduct;
import com.ppossatto.catalog.domain.model.StoreSearch;
import java.util.Optional;
import java.util.UUID;

/** Only active products. For all of it, the others do not exist. */
public interface StoreProductRepository {

    Optional<StoreProduct> find(UUID id);

    Page<StoreProduct> search(StoreSearch search);
}
