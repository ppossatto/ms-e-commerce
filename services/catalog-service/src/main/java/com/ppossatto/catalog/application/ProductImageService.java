package com.ppossatto.catalog.application;

import com.ppossatto.catalog.domain.model.BusinessRuleException;
import com.ppossatto.catalog.domain.model.ImageFile;
import com.ppossatto.catalog.domain.model.ImageType;
import com.ppossatto.catalog.domain.model.NotFoundException;
import com.ppossatto.catalog.domain.model.Product;
import com.ppossatto.catalog.domain.model.ProductDetails.Image;
import com.ppossatto.catalog.domain.port.in.AddProductImageUseCase;
import com.ppossatto.catalog.domain.port.in.DeleteProductImageUseCase;
import com.ppossatto.catalog.domain.port.out.ImageStorage;
import com.ppossatto.catalog.domain.port.out.ProductImageRepository;
import com.ppossatto.catalog.domain.port.out.ProductRepository;
import com.ppossatto.catalog.domain.port.out.Transactions;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;

/** The storage and the database share no transaction. A file without a row is only space; the opposite never happens. */
public class ProductImageService implements AddProductImageUseCase, DeleteProductImageUseCase {

    private static final int MAX_IMAGES = 5;

    private final ProductRepository products;
    private final ProductImageRepository images;
    private final ImageStorage storage;
    private final Transactions transactions;

    public ProductImageService(
            ProductRepository products,
            ProductImageRepository images,
            ImageStorage storage,
            Transactions transactions) {
        this.products = products;
        this.images = images;
        this.storage = storage;
        this.transactions = transactions;
    }

    @Override
    public Image add(UUID productId, ImageFile file) {
        ImageType type = typeOf(file);
        // Before the upload, to reject what will fail anyway
        int current = products.findDetails(productId)
                .orElseThrow(ProductImageService::productNotFound)
                .images()
                .size();
        checkLimit(current);

        UUID id = UUID.randomUUID();
        String key = "products/%s/%s.%s".formatted(productId, id, type.extension());
        storage.store(key, type, file); // outside the transaction: a slow upload does not hold a connection
        try {
            return transactions.run(() -> {
                lock(productId);
                int position = images.findAll(productId).size();
                checkLimit(position); // again: another upload may have finished first
                Image image = new Image(id, key, position);
                images.add(productId, image, type, file.size());
                return image;
            });
        } catch (RuntimeException e) {
            storage.delete(key);
            throw e;
        }
    }

    @Override
    public void delete(UUID productId, UUID imageId) {
        String key = transactions.run(() -> {
            Product product = lock(productId);
            List<Image> current = images.findAll(productId);
            Image image = current.stream()
                    .filter(candidate -> candidate.id().equals(imageId))
                    .findFirst()
                    .orElseThrow(() -> new NotFoundException("Image not found"));
            if (product.isActive() && current.size() == 1) {
                throw new BusinessRuleException("An active product needs at least one image");
            }
            images.delete(productId, image);
            return image.objectKey();
        });
        storage.delete(key); // after the commit: a file cannot be recovered
    }

    private Product lock(UUID productId) {
        return products.lock(productId).orElseThrow(ProductImageService::productNotFound);
    }

    private static void checkLimit(int images) {
        if (images >= MAX_IMAGES) {
            throw new BusinessRuleException("A product can have up to " + MAX_IMAGES + " images");
        }
    }

    private static ImageType typeOf(ImageFile file) {
        try (InputStream content = file.content().open()) {
            return ImageType.of(content.readNBytes(ImageType.SIGNATURE_LENGTH))
                    .orElseThrow(() -> new BusinessRuleException("The file is not a JPEG, PNG or WebP image"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static NotFoundException productNotFound() {
        return new NotFoundException("Product not found");
    }
}
