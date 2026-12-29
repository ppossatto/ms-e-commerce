package com.ppossatto.catalog.domain.port.out;

import com.ppossatto.catalog.domain.model.Category;
import com.ppossatto.catalog.domain.model.CategoryDetails;
import com.ppossatto.catalog.domain.model.ShownCategory;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface CategoryRepository {

    /**
     * Reads the categories and keeps everyone else from changing them, or adding products to them, until the
     * transaction ends. The ones that do not exist are left out.
     */
    List<Category> lock(Set<UUID> ids);

    /** Throws ConflictException when another category has the slug. */
    void add(Category category);

    /** Throws ConflictException when another category has the slug. */
    void update(Category category);

    void delete(UUID id);

    boolean hasSubcategories(UUID id);

    /** Products of any status, without the deleted ones. */
    boolean hasProducts(UUID id);

    CategoryDetails findDetails(UUID id);

    List<CategoryDetails> findAllDetails();

    /** Always from the database. See ShownCategories. */
    List<ShownCategory> findShown();
}
