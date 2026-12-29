package com.ppossatto.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.ppossatto.catalog.domain.model.BusinessRuleException;
import com.ppossatto.catalog.domain.model.ProductAvailability;
import com.ppossatto.catalog.domain.model.Reservation;
import com.ppossatto.catalog.domain.model.ReservationStatus;
import com.ppossatto.catalog.domain.model.Stock;
import com.ppossatto.catalog.domain.port.in.ReserveStockUseCase.NotEnoughStock;
import com.ppossatto.catalog.domain.port.in.ReserveStockUseCase.Reserved;
import com.ppossatto.catalog.domain.port.out.ReservationRepository;
import com.ppossatto.catalog.domain.port.out.StockRepository;
import com.ppossatto.catalog.domain.port.out.Transactions;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

    static final Instant NOW = Instant.parse("2026-12-29T12:00:00Z");
    static final Instant EXPIRES_AT = NOW.plus(Duration.ofMinutes(15));
    static final UUID ORDER = UUID.randomUUID();
    static final UUID MUG = UUID.randomUUID();
    static final UUID CUP = UUID.randomUUID();
    static final Map<UUID, Integer> ITEMS = Map.of(MUG, 2, CUP, 1);

    @Mock
    StockRepository stocks;

    @Mock
    ReservationRepository reservations;

    ReservationService service;

    @BeforeEach
    void setUp() {
        service = new ReservationService(
                stocks,
                reservations,
                new NoTransactions(),
                Clock.fixed(NOW, ZoneOffset.UTC),
                new ReservationService.Times(Duration.ofMinutes(15), Duration.ofMinutes(5)));
    }

    @Test
    void reservesEveryItem() {
        given(stocks.lockForSale(ITEMS.keySet())).willReturn(Map.of(MUG, new Stock(2, 0), CUP, new Stock(5, 1)));

        assertThat(service.reserve(ORDER, ITEMS)).isEqualTo(new Reserved(EXPIRES_AT));

        then(stocks).should().update(MUG, new Stock(2, 2));
        then(stocks).should().update(CUP, new Stock(5, 2));
        then(reservations).should().add(new Reservation(ORDER, ITEMS, ReservationStatus.PENDING, EXPIRES_AT));
    }

    @Test
    void reservesNothingWhenOneItemIsMissing() {
        given(stocks.lockForSale(ITEMS.keySet())).willReturn(Map.of(MUG, new Stock(2, 1), CUP, new Stock(5, 1)));

        assertThat(service.reserve(ORDER, ITEMS))
                .isEqualTo(new NotEnoughStock(List.of(new ProductAvailability(MUG, 1))));

        thenNothingChanged();
    }

    @Test
    void aProductThatIsNotForSaleHasNoUnits() {
        given(stocks.lockForSale(ITEMS.keySet())).willReturn(Map.of(CUP, new Stock(5, 1)));

        assertThat(service.reserve(ORDER, ITEMS))
                .isEqualTo(new NotEnoughStock(List.of(new ProductAvailability(MUG, 0))));
    }

    @ParameterizedTest
    @EnumSource(names = {"PENDING", "CONFIRMED"})
    void theSameRequestGetsTheFirstReservation(ReservationStatus status) {
        given(reservations.find(ORDER)).willReturn(Optional.of(new Reservation(ORDER, ITEMS, status, NOW)));

        assertThat(service.reserve(ORDER, ITEMS)).isEqualTo(new Reserved(NOW));

        thenNothingChanged();
    }

    @Test
    void anOrderHasOnlyOneReservation() {
        given(reservations.find(ORDER))
                .willReturn(Optional.of(new Reservation(ORDER, Map.of(MUG, 1), ReservationStatus.PENDING, NOW)))
                .willReturn(Optional.of(new Reservation(ORDER, ITEMS, ReservationStatus.RELEASED, NOW)));

        assertThatThrownBy(() -> service.reserve(ORDER, ITEMS)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.reserve(ORDER, ITEMS)).isInstanceOf(BusinessRuleException.class);

        thenNothingChanged();
    }

    @Test
    void releasesWhatStaysExpired() {
        given(reservations.lockExpired(NOW.minus(Duration.ofMinutes(5))))
                .willReturn(Optional.of(new Reservation(ORDER, ITEMS, ReservationStatus.PENDING, NOW)))
                .willReturn(Optional.empty());
        given(stocks.lockAll(ITEMS.keySet())).willReturn(Map.of(MUG, new Stock(2, 2), CUP, new Stock(5, 2)));

        assertThat(service.releaseExpired()).isEqualTo(1);

        then(stocks).should().update(MUG, new Stock(2, 0));
        then(stocks).should().update(CUP, new Stock(5, 1));
        then(reservations).should().changeStatus(ORDER, ReservationStatus.RELEASED);
    }

    @Test
    void aPaidOrderTakesItsUnitsOutOfTheStock() {
        givenAReservation(ReservationStatus.PENDING);
        given(stocks.lockAll(ITEMS.keySet())).willReturn(Map.of(MUG, new Stock(9, 2), CUP, new Stock(5, 3)));

        assertThat(service.confirm(ORDER)).isTrue();

        then(stocks).should().update(MUG, new Stock(7, 0));
        then(stocks).should().update(CUP, new Stock(4, 2));
        then(reservations).should().changeStatus(ORDER, ReservationStatus.CONFIRMED);
    }

    @ParameterizedTest
    @EnumSource(names = {"CONFIRMED", "RELEASED"})
    void onlyAPendingReservationIsConfirmed(ReservationStatus status) {
        givenAReservation(status);

        assertThat(service.confirm(ORDER)).isFalse();

        thenNothingChanged();
    }

    @Test
    void cancellingAnUnpaidOrderReleasesItsUnits() {
        givenAReservation(ReservationStatus.PENDING);
        given(stocks.lockAll(ITEMS.keySet())).willReturn(Map.of(MUG, new Stock(9, 2), CUP, new Stock(5, 3)));

        assertThat(service.cancel(ORDER)).isTrue();

        then(stocks).should().update(MUG, new Stock(9, 0));
        then(stocks).should().update(CUP, new Stock(5, 2));
        then(reservations).should().changeStatus(ORDER, ReservationStatus.RELEASED);
    }

    @Test
    void cancellingAPaidOrderPutsItsUnitsBack() {
        givenAReservation(ReservationStatus.CONFIRMED);
        given(stocks.lockAll(ITEMS.keySet())).willReturn(Map.of(MUG, new Stock(7, 0), CUP, new Stock(4, 2)));

        assertThat(service.cancel(ORDER)).isTrue();

        then(stocks).should().update(MUG, new Stock(9, 0));
        then(stocks).should().update(CUP, new Stock(5, 2));
        then(reservations).should().changeStatus(ORDER, ReservationStatus.RELEASED);
    }

    @Test
    void aReleasedReservationIsNotReleasedAgain() {
        givenAReservation(ReservationStatus.RELEASED);

        assertThat(service.cancel(ORDER)).isFalse();

        thenNothingChanged();
    }

    @Test
    void anOrderWithoutReservationIsIgnored() {
        assertThat(service.confirm(ORDER)).isFalse();
        assertThat(service.cancel(ORDER)).isFalse();

        thenNothingChanged();
    }

    private void givenAReservation(ReservationStatus status) {
        given(reservations.lock(ORDER)).willReturn(Optional.of(new Reservation(ORDER, ITEMS, status, NOW)));
    }

    private void thenNothingChanged() {
        then(stocks).should(never()).update(any(), any());
        then(reservations).should(never()).add(any());
    }

    /** Not a lambda: the method of the interface is generic. */
    static class NoTransactions implements Transactions {

        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    }
}
