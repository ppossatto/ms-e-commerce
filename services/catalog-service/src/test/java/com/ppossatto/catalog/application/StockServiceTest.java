package com.ppossatto.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.ppossatto.catalog.domain.model.BusinessRuleException;
import com.ppossatto.catalog.domain.model.NotFoundException;
import com.ppossatto.catalog.domain.model.Stock;
import com.ppossatto.catalog.domain.model.StockAdjustment;
import com.ppossatto.catalog.domain.port.out.StockRepository;
import com.ppossatto.catalog.domain.port.out.StockRepository.AppliedAdjustment;
import com.ppossatto.catalog.domain.port.out.Transactions;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StockServiceTest {

    static final UUID KEY = UUID.randomUUID();
    static final UUID PRODUCT = UUID.randomUUID();
    static final UUID ADMIN = UUID.randomUUID();

    @Mock
    StockRepository repository;

    StockService service;

    @BeforeEach
    void setUp() {
        service = new StockService(repository, new NoTransactions());
    }

    @Test
    void changesTheStockAndKeepsTheAdjustment() {
        StockAdjustment adjustment = new StockAdjustment(KEY, PRODUCT, 5, "Delivery", ADMIN);
        given(repository.lock(PRODUCT)).willReturn(Optional.of(new Stock(10, 2)));
        given(repository.findAdjustment(KEY)).willReturn(Optional.empty());

        Stock result = service.adjust(adjustment);

        assertThat(result).isEqualTo(new Stock(15, 2));
        then(repository).should().update(PRODUCT, result);
        then(repository).should().addAdjustment(new AppliedAdjustment(adjustment, result));
    }

    @Test
    void aRepeatedKeyReturnsTheFirstResult() {
        StockAdjustment adjustment = new StockAdjustment(KEY, PRODUCT, 5, null, ADMIN);
        given(repository.lock(PRODUCT)).willReturn(Optional.of(new Stock(99, 0)));
        given(repository.findAdjustment(KEY))
                .willReturn(Optional.of(new AppliedAdjustment(adjustment, new Stock(15, 2))));

        assertThat(service.adjust(adjustment)).isEqualTo(new Stock(15, 2));

        thenNothingChanged();
    }

    @Test
    void aKeyOfAnotherAdjustmentIsRejected() {
        StockAdjustment first = new StockAdjustment(KEY, PRODUCT, 5, null, ADMIN);
        given(repository.lock(PRODUCT)).willReturn(Optional.of(new Stock(15, 2)));
        given(repository.findAdjustment(KEY)).willReturn(Optional.of(new AppliedAdjustment(first, new Stock(15, 2))));

        assertThatThrownBy(() -> service.adjust(new StockAdjustment(KEY, PRODUCT, 6, null, ADMIN)))
                .isInstanceOf(BusinessRuleException.class);

        thenNothingChanged();
    }

    @Test
    void anUnknownProductIsNotFound() {
        given(repository.lock(PRODUCT)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.adjust(new StockAdjustment(KEY, PRODUCT, 5, null, ADMIN)))
                .isInstanceOf(NotFoundException.class);
    }

    private void thenNothingChanged() {
        then(repository).should(never()).update(any(), any());
        then(repository).should(never()).addAdjustment(any());
    }

    /** Not a lambda: the method of the interface is generic. */
    static class NoTransactions implements Transactions {

        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    }
}
