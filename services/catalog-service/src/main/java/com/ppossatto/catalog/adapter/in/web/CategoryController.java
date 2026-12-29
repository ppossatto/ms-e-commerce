package com.ppossatto.catalog.adapter.in.web;

import com.ppossatto.catalog.adapter.in.web.api.CategoriesApi;
import com.ppossatto.catalog.adapter.in.web.api.model.StoreCategory;
import com.ppossatto.catalog.adapter.in.web.api.model.StoreCategoryList;
import com.ppossatto.catalog.adapter.in.web.api.model.StoreSubcategory;
import com.ppossatto.catalog.domain.model.ShownCategory;
import com.ppossatto.catalog.domain.port.in.ListCategoriesUseCase;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CategoryController implements CategoriesApi {

    private final ListCategoriesUseCase listCategories;

    CategoryController(ListCategoriesUseCase listCategories) {
        this.listCategories = listCategories;
    }

    @Override
    public ResponseEntity<StoreCategoryList> listCategories() {
        return ResponseEntity.ok(new StoreCategoryList(listCategories.listShown().stream()
                .map(CategoryController::toCategory)
                .toList()));
    }

    private static StoreCategory toCategory(ShownCategory category) {
        return new StoreCategory(
                category.id(),
                category.name(),
                category.slug(),
                category.productCount(),
                category.subcategories().stream()
                        .map(CategoryController::toSubcategory)
                        .toList());
    }

    private static StoreSubcategory toSubcategory(ShownCategory category) {
        return new StoreSubcategory(category.id(), category.name(), category.slug(), category.productCount());
    }
}
