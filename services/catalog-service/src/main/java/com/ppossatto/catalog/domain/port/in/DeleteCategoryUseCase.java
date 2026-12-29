package com.ppossatto.catalog.domain.port.in;

import java.util.UUID;

public interface DeleteCategoryUseCase {

    /** Only a category without products or subcategories. */
    void delete(UUID id);
}
