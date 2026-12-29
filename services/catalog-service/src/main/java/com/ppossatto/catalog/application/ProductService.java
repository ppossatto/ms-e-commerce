package com.ppossatto.catalog.application;

import com.ppossatto.catalog.domain.model.BusinessRuleException;
import com.ppossatto.catalog.domain.model.ConflictException;
import com.ppossatto.catalog.domain.model.Money;
import com.ppossatto.catalog.domain.model.NotFoundException;
import com.ppossatto.catalog.domain.model.Page;
import com.ppossatto.catalog.domain.model.Product;
import com.ppossatto.catalog.domain.model.ProductDetails;
import com.ppossatto.catalog.domain.model.ProductSearch;
import com.ppossatto.catalog.domain.port.in.CreateProductUseCase;
import com.ppossatto.catalog.domain.port.in.DeleteProductUseCase;
import com.ppossatto.catalog.domain.port.in.FindProductsUseCase;
import com.ppossatto.catalog.domain.port.in.UpdateProductUseCase;
import com.ppossatto.catalog.domain.port.out.ProductRepository;
import com.ppossatto.catalog.domain.port.out.ShownCategories;
import com.ppossatto.catalog.domain.port.out.Transactions;
import java.util.UUID;

public class ProductService
        implements FindProductsUseCase, CreateProductUseCase, UpdateProductUseCase, DeleteProductUseCase {

    private final ProductRepository repository;
    private final ShownCategories shownCategories;
    private final Transactions transactions;

    public ProductService(ProductRepository repository, ShownCategories shownCategories, Transactions transactions) {
        this.repository = repository;
        this.shownCategories = shownCategories;
        this.transactions = transactions;
    }

    @Override
    public ProductDetails find(UUID id) {
        return repository.findDetails(id).orElseThrow(ProductService::notFound);
    }

    @Override
    public Page<ProductDetails> search(ProductSearch search) {
        return repository.search(search);
    }

    /** The categories of the store do not change: they count only active products. */
    @Override
    public ProductDetails create(CreateProductCommand command) {
        Product product = Product.draft(
                Product.HOUSE_SELLER,
                command.categoryId(),
                command.sku(),
                command.name(),
                command.description(),
                new Money(command.priceInCents(), command.currency()));
        return transactions.run(() -> {
            repository.add(product, command.initialStock());
            return find(product.id());
        });
    }

    @Override
    public ProductDetails update(UpdateProductCommand command) {
        Money price = new Money(command.priceInCents(), command.currency());
        Change change = transactions.run(() -> {
            Product before = lock(command.id());
            if (before.version() != command.version()) {
                throw new ConflictException("The product was changed by someone else. Read it again.");
            }
            Product after = before.change(
                    command.categoryId(),
                    command.sku(),
                    command.name(),
                    command.description(),
                    price,
                    command.status());
            if (after.isActive() && !repository.hasImages(after.id())) {
                throw new BusinessRuleException("An active product needs at least one image");
            }
            repository.update(after);
            return new Change(find(after.id()), before.isActive() || after.isActive());
        });
        if (change.seenInTheStore()) {
            shownCategories.forget();
        }
        return change.product();
    }

    @Override
    public void delete(UUID id) {
        boolean wasActive = transactions.run(() -> {
            Product product = lock(id);
            repository.delete(id);
            return product.isActive();
        });
        if (wasActive) {
            shownCategories.forget();
        }
    }

    private Product lock(UUID id) {
        return repository.lock(id).orElseThrow(ProductService::notFound);
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Product not found");
    }

    private record Change(ProductDetails product, boolean seenInTheStore) {}
}
