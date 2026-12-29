package com.ppossatto.catalog.adapter.in.web;

import com.ppossatto.catalog.adapter.in.web.api.ProductsApi;
import com.ppossatto.catalog.adapter.in.web.api.model.CategorySummary;
import com.ppossatto.catalog.adapter.in.web.api.model.Money;
import com.ppossatto.catalog.adapter.in.web.api.model.Product;
import com.ppossatto.catalog.adapter.in.web.api.model.ProductPage;
import com.ppossatto.catalog.adapter.in.web.api.model.ProductSort;
import com.ppossatto.catalog.adapter.in.web.api.model.ProductSummary;
import com.ppossatto.catalog.domain.model.Page;
import com.ppossatto.catalog.domain.model.StoreProduct;
import com.ppossatto.catalog.domain.model.StoreSearch;
import com.ppossatto.catalog.domain.model.StoreSort;
import com.ppossatto.catalog.domain.port.in.BrowseStoreUseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ProductController implements ProductsApi {

    private final BrowseStoreUseCase store;
    private final ImageUrls imageUrls;

    ProductController(BrowseStoreUseCase store, ImageUrls imageUrls) {
        this.store = store;
        this.imageUrls = imageUrls;
    }

    @Override
    public ResponseEntity<ProductPage> listProducts(
            String q,
            List<UUID> categoryId,
            Long minPrice,
            Long maxPrice,
            Integer minRating,
            Boolean inStock,
            ProductSort sort,
            Integer page,
            Integer size) {
        Page<StoreProduct> found = store.search(new StoreSearch(
                q, categoryId, minPrice, maxPrice, minRating, inStock, StoreSort.valueOf(sort.name()), page, size));
        return ResponseEntity.ok(new ProductPage(
                found.items().stream().map(this::toSummary).toList(),
                found.number(),
                found.size(),
                found.totalItems(),
                found.totalPages()));
    }

    @Override
    public ResponseEntity<Product> getProduct(UUID productId) {
        StoreProduct product = store.find(productId);
        return ResponseEntity.ok(new Product(
                product.id(),
                product.name(),
                product.description(),
                new CategorySummary(
                        product.category().id(),
                        product.category().name(),
                        product.category().slug()),
                price(product),
                imageUrls.toResponse(product.images()),
                product.inStock(),
                product.ratingAverage(),
                product.reviewCount()));
    }

    private ProductSummary toSummary(StoreProduct product) {
        return new ProductSummary(
                product.id(),
                product.name(),
                price(product),
                imageUrls.mainImage(product.images()),
                product.inStock(),
                product.ratingAverage(),
                product.reviewCount());
    }

    private static Money price(StoreProduct product) {
        return new Money(product.price().amount(), product.price().currency());
    }
}
