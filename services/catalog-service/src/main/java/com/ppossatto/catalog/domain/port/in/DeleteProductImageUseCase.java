package com.ppossatto.catalog.domain.port.in;

import java.util.UUID;

public interface DeleteProductImageUseCase {

    /** The next images move one position. When it is the main image, the next one takes its place. */
    void delete(UUID productId, UUID imageId);
}
