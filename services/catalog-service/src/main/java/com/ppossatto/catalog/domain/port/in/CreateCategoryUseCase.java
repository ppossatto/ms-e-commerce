package com.ppossatto.catalog.domain.port.in;

import com.ppossatto.catalog.domain.model.CategoryDetails;
import com.ppossatto.catalog.domain.model.CategoryStatus;
import java.util.UUID;

public interface CreateCategoryUseCase {

    CategoryDetails create(CreateCategoryCommand command);

    /** The parent, the slug and the description can be null. */
    record CreateCategoryCommand(UUID parentId, String name, String slug, String description, CategoryStatus status) {}
}
