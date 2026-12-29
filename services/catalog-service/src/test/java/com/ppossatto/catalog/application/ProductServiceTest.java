package com.ppossatto.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.assertArg;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

import com.ppossatto.catalog.domain.model.BusinessRuleException;
import com.ppossatto.catalog.domain.model.ConflictException;
import com.ppossatto.catalog.domain.model.Money;
import com.ppossatto.catalog.domain.model.NotFoundException;
import com.ppossatto.catalog.domain.model.Product;
import com.ppossatto.catalog.domain.model.ProductDetails;
import com.ppossatto.catalog.domain.model.ProductStatus;
import com.ppossatto.catalog.domain.port.in.CreateProductUseCase.CreateProductCommand;
import com.ppossatto.catalog.domain.port.in.UpdateProductUseCase.UpdateProductCommand;
import com.ppossatto.catalog.domain.port.out.ProductRepository;
import com.ppossatto.catalog.domain.port.out.ShownCategories;
import com.ppossatto.catalog.domain.port.out.Transactions;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    static final UUID ID = UUID.randomUUID();
    static final UUID CATEGORY = UUID.randomUUID();
    static final ProductDetails DETAILS = new ProductDetails(null, null, null, null);

    @Mock
    ProductRepository repository;

    @Mock
    ShownCategories shownCategories;

    @Spy
    Transactions transactions = new NoTransactions();

    ProductService service;

    @BeforeEach
    void setUp() {
        service = new ProductService(repository, shownCategories, transactions);
    }

    @Test
    void aNewProductIsADraftOfTheHouseSeller() {
        given(repository.findDetails(any())).willReturn(Optional.of(DETAILS));

        service.create(new CreateProductCommand(CATEGORY, " SKU-1 ", "Mug", "", 999, "EUR", 25));

        then(repository)
                .should()
                .add(
                        assertArg(product -> {
                            assertThat(product.status()).isEqualTo(ProductStatus.DRAFT);
                            assertThat(product.sellerId()).isEqualTo(Product.HOUSE_SELLER);
                            assertThat(product.sku()).isEqualTo("SKU-1");
                        }),
                        eq(25));
        then(shownCategories).shouldHaveNoInteractions();
    }

    @Test
    void rejectsAnotherCurrency() {
        CreateProductCommand command = new CreateProductCommand(CATEGORY, "SKU-1", "Mug", "", 999, "USD", 25);

        assertThatThrownBy(() -> service.create(command)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void anActiveProductNeedsAnImage() {
        given(repository.lock(ID)).willReturn(Optional.of(product(ProductStatus.DRAFT)));

        assertThatThrownBy(() -> service.update(changeTo(ProductStatus.ACTIVE, 0)))
                .isInstanceOf(BusinessRuleException.class);

        thenNothingChanged();
    }

    @Test
    void aHiddenProductCannotBeChanged() {
        given(repository.lock(ID)).willReturn(Optional.of(product(ProductStatus.HIDDEN)));

        assertThatThrownBy(() -> service.update(changeTo(ProductStatus.ACTIVE, 0)))
                .isInstanceOf(BusinessRuleException.class);

        thenNothingChanged();
    }

    @Test
    void anOldVersionChangesNothing() {
        given(repository.lock(ID)).willReturn(Optional.of(product(ProductStatus.DRAFT)));

        assertThatThrownBy(() -> service.update(changeTo(ProductStatus.DRAFT, 7)))
                .isInstanceOf(ConflictException.class);

        thenNothingChanged();
    }

    @ParameterizedTest
    @CsvSource({"DRAFT, DRAFT, false", "DRAFT, ACTIVE, true", "ACTIVE, ACTIVE, true", "ACTIVE, DRAFT, true"})
    void cleansTheCategoriesOnlyWhenTheStoreSeesTheProduct(ProductStatus before, ProductStatus after, boolean cleans) {
        given(repository.lock(ID)).willReturn(Optional.of(product(before)));
        given(repository.findDetails(ID)).willReturn(Optional.of(DETAILS));
        if (after == ProductStatus.ACTIVE) {
            given(repository.hasImages(ID)).willReturn(true);
        }

        service.update(changeTo(after, 0));

        InOrder order = inOrder(transactions, shownCategories);
        order.verify(transactions).run(any());
        order.verify(shownCategories, cleans ? times(1) : never()).forget();
    }

    @ParameterizedTest
    @CsvSource({"DRAFT, false", "ACTIVE, true"})
    void deletesAProduct(ProductStatus status, boolean cleans) {
        given(repository.lock(ID)).willReturn(Optional.of(product(status)));

        service.delete(ID);

        then(repository).should().delete(ID);
        then(shownCategories).should(cleans ? times(1) : never()).forget();
    }

    @Test
    void anUnknownProductIsNotFound() {
        assertThatThrownBy(() -> service.find(ID)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.delete(ID)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.update(changeTo(ProductStatus.DRAFT, 0)))
                .isInstanceOf(NotFoundException.class);
    }

    private void thenNothingChanged() {
        then(repository).should(never()).update(any());
        then(shownCategories).shouldHaveNoInteractions();
    }

    private static Product product(ProductStatus status) {
        return new Product(ID, Product.HOUSE_SELLER, CATEGORY, "SKU-1", "Mug", "", new Money(999, "EUR"), status, 0);
    }

    private static UpdateProductCommand changeTo(ProductStatus status, long version) {
        return new UpdateProductCommand(ID, CATEGORY, "SKU-1", "Mug", "", 999, "EUR", status, version);
    }

    /** Not a lambda: the method of the interface is generic. */
    static class NoTransactions implements Transactions {

        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    }
}
