package com.ppossatto.catalog.domain.port.in;

import com.ppossatto.catalog.domain.model.CategoryDetails;
import com.ppossatto.catalog.domain.model.ShownCategory;
import java.util.List;

public interface ListCategoriesUseCase {

    /** The first level of the store menu, with the subcategories inside. */
    List<ShownCategory> listShown();

    /** Every category, for the admin. */
    List<CategoryDetails> listAll();
}
