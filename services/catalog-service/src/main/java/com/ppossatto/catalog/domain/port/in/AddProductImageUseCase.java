package com.ppossatto.catalog.domain.port.in;

import com.ppossatto.catalog.domain.model.ImageFile;
import com.ppossatto.catalog.domain.model.ProductDetails.Image;
import java.util.UUID;

public interface AddProductImageUseCase {

    /** Adds it after the current ones. */
    Image add(UUID productId, ImageFile file);
}
