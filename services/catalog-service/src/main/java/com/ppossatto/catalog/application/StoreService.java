package com.ppossatto.catalog.application;

import com.ppossatto.catalog.domain.model.NotFoundException;
import com.ppossatto.catalog.domain.model.Page;
import com.ppossatto.catalog.domain.model.StoreProduct;
import com.ppossatto.catalog.domain.model.StoreSearch;
import com.ppossatto.catalog.domain.port.in.BrowseStoreUseCase;
import com.ppossatto.catalog.domain.port.out.StoreProductRepository;
import java.util.UUID;

public class StoreService implements BrowseStoreUseCase {

    private final StoreProductRepository repository;

    public StoreService(StoreProductRepository repository) {
        this.repository = repository;
    }

    @Override
    public StoreProduct find(UUID id) {
        return repository.find(id).orElseThrow(() -> new NotFoundException("Product not found"));
    }

    @Override
    public Page<StoreProduct> search(StoreSearch search) {
        return repository.search(search);
    }
}
