package com.ppossatto.catalog.domain.port.out;

import com.ppossatto.catalog.domain.model.Page;
import com.ppossatto.catalog.domain.model.Product;
import com.ppossatto.catalog.domain.model.ProductDetails;
import com.ppossatto.catalog.domain.port.in.FindProductsUseCase.ProductSearch;
import java.util.Optional;
import java.util.UUID;

/** For all of it, a deleted product does not exist. */
public interface ProductRepository {

    /** Reads the product and keeps everyone else from changing it until the transaction ends. */
    Optional<Product> lock(UUID id);

    /** Throws ConflictException for a repeated SKU, and BusinessRuleException when the category does not exist. */
    void add(Product product, int initialStock);

    /** Throws the same exceptions as add. */
    void update(Product product);

    void delete(UUID id);

    boolean hasImages(UUID id);

    Optional<ProductDetails> findDetails(UUID id);

    Page<ProductDetails> search(ProductSearch search);
}
