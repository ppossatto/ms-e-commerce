package com.ppossatto.catalog.adapter.out.cache;

import com.ppossatto.catalog.domain.model.ShownCategory;
import com.ppossatto.catalog.domain.port.out.CategoryRepository;
import com.ppossatto.catalog.domain.port.out.ShownCategories;
import java.util.List;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

/** The cache "categories" is configured in config/CacheConfig. It has one entry: the whole list. */
@Component
class ShownCategoriesCache implements ShownCategories {

    private final CategoryRepository repository;

    ShownCategoriesCache(CategoryRepository repository) {
        this.repository = repository;
    }

    @Override
    @Cacheable(cacheNames = "categories", key = "'shown'")
    public List<ShownCategory> findAll() {
        return repository.findShown();
    }

    @Override
    @CacheEvict(cacheNames = "categories", key = "'shown'")
    public void forget() {
        // The annotation does the work
    }
}
