package com.ppossatto.catalog.adapter.in.web;

import com.ppossatto.catalog.adapter.in.web.api.AdminCategoriesApi;
import com.ppossatto.catalog.adapter.in.web.api.model.AdminCategory;
import com.ppossatto.catalog.adapter.in.web.api.model.AdminCategoryList;
import com.ppossatto.catalog.adapter.in.web.api.model.CategoryStatus;
import com.ppossatto.catalog.adapter.in.web.api.model.CategorySummary;
import com.ppossatto.catalog.adapter.in.web.api.model.CreateCategoryRequest;
import com.ppossatto.catalog.adapter.in.web.api.model.UpdateCategoryRequest;
import com.ppossatto.catalog.domain.model.Category;
import com.ppossatto.catalog.domain.model.CategoryDetails;
import com.ppossatto.catalog.domain.port.in.CreateCategoryUseCase;
import com.ppossatto.catalog.domain.port.in.CreateCategoryUseCase.CreateCategoryCommand;
import com.ppossatto.catalog.domain.port.in.DeleteCategoryUseCase;
import com.ppossatto.catalog.domain.port.in.ListCategoriesUseCase;
import com.ppossatto.catalog.domain.port.in.UpdateCategoryUseCase;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AdminCategoryController implements AdminCategoriesApi {

    private final ListCategoriesUseCase listCategories;
    private final CreateCategoryUseCase createCategory;
    private final UpdateCategoryUseCase updateCategory;
    private final DeleteCategoryUseCase deleteCategory;

    AdminCategoryController(
            ListCategoriesUseCase listCategories,
            CreateCategoryUseCase createCategory,
            UpdateCategoryUseCase updateCategory,
            DeleteCategoryUseCase deleteCategory) {
        this.listCategories = listCategories;
        this.createCategory = createCategory;
        this.updateCategory = updateCategory;
        this.deleteCategory = deleteCategory;
    }

    @Override
    public ResponseEntity<AdminCategoryList> listAdminCategories() {
        return ResponseEntity.ok(new AdminCategoryList(listCategories.listAll().stream()
                .map(AdminCategoryController::toResponse)
                .toList()));
    }

    /** No Location: there is no operation to read only one category. */
    @Override
    public ResponseEntity<AdminCategory> createCategory(CreateCategoryRequest request) {
        CategoryDetails created = createCategory.create(new CreateCategoryCommand(
                request.parentId(), request.name(), request.slug(), request.description(), toDomain(request.status())));
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(created));
    }

    @Override
    public ResponseEntity<AdminCategory> updateCategory(UUID categoryId, UpdateCategoryRequest request) {
        CategoryDetails updated = updateCategory.update(new Category(
                categoryId,
                request.parentId(),
                request.name(),
                request.slug(),
                request.description(),
                toDomain(request.status()),
                request.version()));
        return ResponseEntity.ok(toResponse(updated));
    }

    @Override
    public ResponseEntity<Void> deleteCategory(UUID categoryId) {
        deleteCategory.delete(categoryId);
        return ResponseEntity.noContent().build();
    }

    private static AdminCategory toResponse(CategoryDetails details) {
        Category category = details.category();
        CategorySummary parent = details.parent() == null
                ? null
                : new CategorySummary(
                        category.parentId(),
                        details.parent().name(),
                        details.parent().slug());
        return new AdminCategory(
                category.id(),
                parent,
                category.name(),
                category.slug(),
                category.description(),
                CategoryStatus.valueOf(category.status().name()),
                details.productCount(),
                category.version());
    }

    private static com.ppossatto.catalog.domain.model.CategoryStatus toDomain(CategoryStatus status) {
        return com.ppossatto.catalog.domain.model.CategoryStatus.valueOf(status.name());
    }
}
