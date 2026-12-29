package com.ppossatto.catalog.domain.port.out;

import com.ppossatto.catalog.domain.model.ShownCategory;
import java.util.List;

/** The categories of the store, kept in the cache. */
public interface ShownCategories {

    List<ShownCategory> findAll();

    /** Call it after the commit of any change in the categories or in the active products. */
    void forget();
}
