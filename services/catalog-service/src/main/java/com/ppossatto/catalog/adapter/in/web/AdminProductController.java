package com.ppossatto.catalog.adapter.in.web;

import com.ppossatto.catalog.adapter.in.web.api.AdminProductsApi;
import com.ppossatto.catalog.adapter.in.web.api.model.AdminProduct;
import com.ppossatto.catalog.adapter.in.web.api.model.AdminProductPage;
import com.ppossatto.catalog.adapter.in.web.api.model.AdminProductSummary;
import com.ppossatto.catalog.adapter.in.web.api.model.CategorySummary;
import com.ppossatto.catalog.adapter.in.web.api.model.CreateProductRequest;
import com.ppossatto.catalog.adapter.in.web.api.model.Money;
import com.ppossatto.catalog.adapter.in.web.api.model.ProductStatus;
import com.ppossatto.catalog.adapter.in.web.api.model.Stock;
import com.ppossatto.catalog.adapter.in.web.api.model.UpdateProductRequest;
import com.ppossatto.catalog.domain.model.Page;
import com.ppossatto.catalog.domain.model.Product;
import com.ppossatto.catalog.domain.model.ProductDetails;
import com.ppossatto.catalog.domain.port.in.CreateProductUseCase;
import com.ppossatto.catalog.domain.port.in.CreateProductUseCase.CreateProductCommand;
import com.ppossatto.catalog.domain.port.in.DeleteProductUseCase;
import com.ppossatto.catalog.domain.port.in.FindProductsUseCase;
import com.ppossatto.catalog.domain.port.in.FindProductsUseCase.ProductSearch;
import com.ppossatto.catalog.domain.port.in.UpdateProductUseCase;
import com.ppossatto.catalog.domain.port.in.UpdateProductUseCase.UpdateProductCommand;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AdminProductController implements AdminProductsApi {

    private final FindProductsUseCase findProducts;
    private final CreateProductUseCase createProduct;
    private final UpdateProductUseCase updateProduct;
    private final DeleteProductUseCase deleteProduct;
    private final ImageUrls imageUrls;

    AdminProductController(
            FindProductsUseCase findProducts,
            CreateProductUseCase createProduct,
            UpdateProductUseCase updateProduct,
            DeleteProductUseCase deleteProduct,
            ImageUrls imageUrls) {
        this.findProducts = findProducts;
        this.createProduct = createProduct;
        this.updateProduct = updateProduct;
        this.deleteProduct = deleteProduct;
        this.imageUrls = imageUrls;
    }

    @Override
    public ResponseEntity<AdminProductPage> listAdminProducts(
            String q, UUID categoryId, ProductStatus status, Integer page, Integer size) {
        Page<ProductDetails> found = findProducts.search(
                new ProductSearch(q, categoryId, status == null ? null : toDomain(status.name()), page, size));
        return ResponseEntity.ok(new AdminProductPage(
                found.items().stream().map(this::toSummary).toList(),
                found.number(),
                found.size(),
                found.totalItems(),
                found.totalPages()));
    }

    @Override
    public ResponseEntity<AdminProduct> getAdminProduct(UUID productId) {
        return ResponseEntity.ok(toResponse(findProducts.find(productId)));
    }

    @Override
    public ResponseEntity<AdminProduct> createProduct(CreateProductRequest request) {
        ProductDetails created = createProduct.create(new CreateProductCommand(
                request.categoryId(),
                request.sku(),
                request.name(),
                request.description(),
                request.price().amount(),
                request.price().currency(),
                request.initialStock()));
        URI location = URI.create(PATH_CREATE_PRODUCT + "/" + created.product().id());
        return ResponseEntity.created(location).body(toResponse(created));
    }

    @Override
    public ResponseEntity<AdminProduct> updateProduct(UUID productId, UpdateProductRequest request) {
        ProductDetails updated = updateProduct.update(new UpdateProductCommand(
                productId,
                request.categoryId(),
                request.sku(),
                request.name(),
                request.description(),
                request.price().amount(),
                request.price().currency(),
                toDomain(request.status().name()),
                request.version()));
        return ResponseEntity.ok(toResponse(updated));
    }

    @Override
    public ResponseEntity<Void> deleteProduct(UUID productId) {
        deleteProduct.delete(productId);
        return ResponseEntity.noContent().build();
    }

    private AdminProduct toResponse(ProductDetails details) {
        Product product = details.product();
        return new AdminProduct(
                product.id(),
                product.sku(),
                product.name(),
                product.description(),
                category(details),
                price(product),
                stock(details),
                ProductStatus.valueOf(product.status().name()),
                imageUrls.toResponse(details.images()),
                product.version());
    }

    private AdminProductSummary toSummary(ProductDetails details) {
        Product product = details.product();
        return new AdminProductSummary(
                product.id(),
                product.sku(),
                product.name(),
                category(details),
                price(product),
                stock(details),
                ProductStatus.valueOf(product.status().name()),
                imageUrls.mainImage(details.images()));
    }

    private static CategorySummary category(ProductDetails details) {
        return new CategorySummary(
                details.category().id(),
                details.category().name(),
                details.category().slug());
    }

    private static Money price(Product product) {
        return new Money(product.price().amount(), product.price().currency());
    }

    private static Stock stock(ProductDetails details) {
        return new Stock(
                details.stock().onHand(),
                details.stock().reserved(),
                details.stock().available());
    }

    private static com.ppossatto.catalog.domain.model.ProductStatus toDomain(String status) {
        return com.ppossatto.catalog.domain.model.ProductStatus.valueOf(status);
    }
}
