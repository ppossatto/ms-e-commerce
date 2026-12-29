package com.ppossatto.catalog.adapter.in.web;

import com.ppossatto.catalog.adapter.in.web.api.AdminProductImagesApi;
import com.ppossatto.catalog.adapter.in.web.api.model.ProductImage;
import com.ppossatto.catalog.domain.model.ImageFile;
import com.ppossatto.catalog.domain.model.ProductDetails.Image;
import com.ppossatto.catalog.domain.port.in.AddProductImageUseCase;
import com.ppossatto.catalog.domain.port.in.DeleteProductImageUseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
class AdminProductImageController implements AdminProductImagesApi {

    private final AddProductImageUseCase addImage;
    private final DeleteProductImageUseCase deleteImage;
    private final ImageUrls imageUrls;

    AdminProductImageController(
            AddProductImageUseCase addImage, DeleteProductImageUseCase deleteImage, ImageUrls imageUrls) {
        this.addImage = addImage;
        this.deleteImage = deleteImage;
        this.imageUrls = imageUrls;
    }

    @Override
    public ResponseEntity<ProductImage> addProductImage(UUID productId, MultipartFile file) {
        Image added = addImage.add(productId, new ImageFile(file.getSize(), file::getInputStream));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(imageUrls.toResponse(List.of(added)).getFirst());
    }

    @Override
    public ResponseEntity<Void> deleteProductImage(UUID productId, UUID imageId) {
        deleteImage.delete(productId, imageId);
        return ResponseEntity.noContent().build();
    }
}
