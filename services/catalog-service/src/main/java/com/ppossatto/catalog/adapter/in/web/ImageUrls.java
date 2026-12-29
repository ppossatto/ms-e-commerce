package com.ppossatto.catalog.adapter.in.web;

import com.ppossatto.catalog.adapter.in.web.api.model.ProductImage;
import com.ppossatto.catalog.domain.model.ProductDetails.Image;
import java.net.URI;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** The database has only the key of an image, so the address can change without touching the data (ADR 0003). */
@Component
class ImageUrls {

    private final String publicUrl;

    ImageUrls(@Value("${app.storage.public-url}") String publicUrl) {
        this.publicUrl = publicUrl;
    }

    List<ProductImage> toResponse(List<Image> images) {
        return images.stream()
                .map(image -> new ProductImage(image.id(), urlOf(image), image.position()))
                .toList();
    }

    /** Null when the product has no images. */
    URI mainImage(List<Image> images) {
        return images.isEmpty() ? null : urlOf(images.getFirst());
    }

    private URI urlOf(Image image) {
        return URI.create(publicUrl + "/" + image.objectKey());
    }
}
