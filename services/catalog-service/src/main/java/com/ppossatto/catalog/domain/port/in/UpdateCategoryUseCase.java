package com.ppossatto.catalog.domain.port.in;

import com.ppossatto.catalog.domain.model.Category;
import com.ppossatto.catalog.domain.model.CategoryDetails;

public interface UpdateCategoryUseCase {

    /** Replaces every field. The version is the one that the admin read. */
    CategoryDetails update(Category category);
}
