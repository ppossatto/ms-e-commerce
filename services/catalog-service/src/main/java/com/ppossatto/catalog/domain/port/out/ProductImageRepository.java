package com.ppossatto.catalog.domain.port.out;

import com.ppossatto.catalog.domain.model.ImageType;
import com.ppossatto.catalog.domain.model.ProductDetails.Image;
import java.util.List;
import java.util.UUID;

/** To change something, lock the product first (ProductRepository.lock). */
public interface ProductImageRepository {

    /** In order. The first one is the main image. */
    List<Image> findAll(UUID productId);

    void add(UUID productId, Image image, ImageType type, long size);

    /** Moves the next ones, so that there are no gaps. */
    void delete(UUID productId, Image image);
}
