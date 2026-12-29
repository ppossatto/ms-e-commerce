package com.ppossatto.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;

import com.ppossatto.catalog.domain.model.BusinessRuleException;
import com.ppossatto.catalog.domain.model.Category;
import com.ppossatto.catalog.domain.model.CategoryDetails;
import com.ppossatto.catalog.domain.model.CategoryStatus;
import com.ppossatto.catalog.domain.model.ConflictException;
import com.ppossatto.catalog.domain.model.NotFoundException;
import com.ppossatto.catalog.domain.port.in.CreateCategoryUseCase.CreateCategoryCommand;
import com.ppossatto.catalog.domain.port.out.CategoryRepository;
import com.ppossatto.catalog.domain.port.out.ShownCategories;
import com.ppossatto.catalog.domain.port.out.Transactions;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    static final Category PARENT = Category.create(null, "Electronics", null, null, CategoryStatus.ACTIVE);
    static final Category CATEGORY = Category.create(null, "Audio", null, null, CategoryStatus.ACTIVE);

    @Mock
    CategoryRepository repository;

    @Mock
    ShownCategories shownCategories;

    @Spy
    Transactions transactions = new NoTransactions();

    CategoryService service;

    @BeforeEach
    void setUp() {
        service = new CategoryService(repository, shownCategories, transactions);
    }

    @Test
    void createsASubcategory() {
        CategoryDetails details = new CategoryDetails(CATEGORY, null, 0);
        given(repository.lock(Set.of(PARENT.id()))).willReturn(List.of(PARENT));
        given(repository.findDetails(any())).willReturn(details);

        CategoryDetails created =
                service.create(new CreateCategoryCommand(PARENT.id(), "Audio", null, null, CategoryStatus.ACTIVE));

        assertThat(created).isSameAs(details);
        then(repository).should().add(any());
    }

    @Test
    void cleansTheCacheAfterTheCommit() {
        given(repository.lock(Set.of(CATEGORY.id()))).willReturn(List.of(CATEGORY));

        service.delete(CATEGORY.id());

        InOrder order = inOrder(transactions, shownCategories);
        order.verify(transactions).run(any());
        order.verify(shownCategories).forget();
    }

    @Test
    void anOldVersionChangesNothing() {
        given(repository.lock(Set.of(CATEGORY.id()))).willReturn(List.of(withVersion(CATEGORY, 1)));

        assertThatThrownBy(() -> service.update(CATEGORY)).isInstanceOf(ConflictException.class);

        thenNothingChanged();
    }

    @Test
    void aCategoryWithSubcategoriesCannotHaveAParent() {
        Category moved = new Category(
                CATEGORY.id(), PARENT.id(), "Audio", "audio", null, CategoryStatus.ACTIVE, CATEGORY.version());
        given(repository.lock(Set.of(CATEGORY.id(), PARENT.id()))).willReturn(List.of(CATEGORY, PARENT));
        given(repository.hasSubcategories(CATEGORY.id())).willReturn(true);

        assertThatThrownBy(() -> service.update(moved)).isInstanceOf(BusinessRuleException.class);

        thenNothingChanged();
    }

    @Test
    void aCategoryWithProductsCannotBeDeleted() {
        given(repository.lock(Set.of(CATEGORY.id()))).willReturn(List.of(CATEGORY));
        given(repository.hasProducts(CATEGORY.id())).willReturn(true);

        assertThatThrownBy(() -> service.delete(CATEGORY.id())).isInstanceOf(ConflictException.class);

        thenNothingChanged();
    }

    @Test
    void aCategoryWithSubcategoriesCannotBeDeleted() {
        given(repository.lock(Set.of(CATEGORY.id()))).willReturn(List.of(CATEGORY));
        given(repository.hasSubcategories(CATEGORY.id())).willReturn(true);

        assertThatThrownBy(() -> service.delete(CATEGORY.id())).isInstanceOf(ConflictException.class);

        thenNothingChanged();
    }

    @Test
    void anUnknownCategoryIsNotFound() {
        UUID id = UUID.randomUUID();
        given(repository.lock(Set.of(id))).willReturn(List.of());

        assertThatThrownBy(() -> service.delete(id)).isInstanceOf(NotFoundException.class);
    }

    private void thenNothingChanged() {
        then(repository).should(never()).update(any());
        then(repository).should(never()).delete(any());
        then(shownCategories).shouldHaveNoInteractions();
    }

    private static Category withVersion(Category category, long version) {
        return new Category(
                category.id(),
                category.parentId(),
                category.name(),
                category.slug(),
                category.description(),
                category.status(),
                version);
    }

    /** Not a lambda: the method of the interface is generic. */
    static class NoTransactions implements Transactions {

        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    }
}
