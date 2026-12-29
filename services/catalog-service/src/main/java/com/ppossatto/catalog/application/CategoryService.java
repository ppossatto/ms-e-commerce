package com.ppossatto.catalog.application;

import com.ppossatto.catalog.domain.model.BusinessRuleException;
import com.ppossatto.catalog.domain.model.Category;
import com.ppossatto.catalog.domain.model.CategoryDetails;
import com.ppossatto.catalog.domain.model.ConflictException;
import com.ppossatto.catalog.domain.model.NotFoundException;
import com.ppossatto.catalog.domain.model.ShownCategory;
import com.ppossatto.catalog.domain.port.in.CreateCategoryUseCase;
import com.ppossatto.catalog.domain.port.in.DeleteCategoryUseCase;
import com.ppossatto.catalog.domain.port.in.ListCategoriesUseCase;
import com.ppossatto.catalog.domain.port.in.UpdateCategoryUseCase;
import com.ppossatto.catalog.domain.port.out.CategoryRepository;
import com.ppossatto.catalog.domain.port.out.ShownCategories;
import com.ppossatto.catalog.domain.port.out.Transactions;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class CategoryService
        implements ListCategoriesUseCase, CreateCategoryUseCase, UpdateCategoryUseCase, DeleteCategoryUseCase {

    private final CategoryRepository repository;
    private final ShownCategories shownCategories;
    private final Transactions transactions;

    public CategoryService(CategoryRepository repository, ShownCategories shownCategories, Transactions transactions) {
        this.repository = repository;
        this.shownCategories = shownCategories;
        this.transactions = transactions;
    }

    @Override
    public List<ShownCategory> listShown() {
        return shownCategories.findAll();
    }

    @Override
    public List<CategoryDetails> listAll() {
        return repository.findAllDetails();
    }

    @Override
    public CategoryDetails create(CreateCategoryCommand command) {
        Category category = Category.create(
                command.parentId(), command.name(), command.slug(), command.description(), command.status());
        return change(() -> {
            category.checkParent(lock(category.parentId()).get(category.parentId()));
            repository.add(category);
            return repository.findDetails(category.id());
        });
    }

    @Override
    public CategoryDetails update(Category category) {
        return change(() -> {
            Map<UUID, Category> locked = lock(category.id(), category.parentId());
            Category current = require(locked.get(category.id()));
            if (current.version() != category.version()) {
                throw new ConflictException("The category was changed by someone else. Read it again.");
            }
            category.checkParent(locked.get(category.parentId()));
            if (category.parentId() != null && repository.hasSubcategories(category.id())) {
                throw new BusinessRuleException("A category with subcategories cannot have a parent");
            }
            repository.update(category);
            return repository.findDetails(category.id());
        });
    }

    @Override
    public void delete(UUID id) {
        change(() -> {
            require(lock(id).get(id));
            if (repository.hasSubcategories(id)) {
                throw new ConflictException("The category has subcategories. Move them or hide the category.");
            }
            if (repository.hasProducts(id)) {
                throw new ConflictException("The category has products. Move them or hide the category.");
            }
            repository.delete(id);
            return null;
        });
    }

    /** The cache is cleaned after the commit. Before it, another request would store the old list again. */
    private <T> T change(Supplier<T> work) {
        T result = transactions.run(work);
        shownCategories.forget();
        return result;
    }

    /** The rules look at the category and its parent, so neither can change until the end. */
    private Map<UUID, Category> lock(UUID... ids) {
        return repository.lock(Stream.of(ids).filter(Objects::nonNull).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Category::id, Function.identity()));
    }

    private static Category require(Category category) {
        if (category == null) {
            throw new NotFoundException("Category not found");
        }
        return category;
    }
}
