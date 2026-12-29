package com.ppossatto.catalog.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StockTest {

    @ParameterizedTest
    @CsvSource({"5, 15", "-3, 7", "-8, 2"})
    void addsAndRemovesUnits(int delta, int onHand) {
        assertThat(new Stock(10, 2).adjust(delta)).isEqualTo(new Stock(onHand, 2));
    }

    @Test
    void cannotBeLowerThanTheReservedUnits() {
        assertThatThrownBy(() -> new Stock(10, 2).adjust(-9))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("The stock cannot be lower than the 2 reserved units");
    }

    @Test
    void cannotBeNegative() {
        assertThatThrownBy(() -> new Stock(10, 0).adjust(-11))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("There are only 10 units");
    }

    @Test
    void reservesAndReleasesUnits() {
        Stock reserved = new Stock(10, 2).reserve(8);

        assertThat(reserved).isEqualTo(new Stock(10, 10));
        assertThat(reserved.available()).isZero();
        assertThat(reserved.release(8)).isEqualTo(new Stock(10, 2));
        assertThatThrownBy(() -> reserved.reserve(1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sellsReservedUnitsAndTakesThemBack() {
        Stock sold = new Stock(10, 3).sell(2);

        assertThat(sold).isEqualTo(new Stock(8, 1));
        assertThat(sold.restock(2)).isEqualTo(new Stock(10, 1));
    }

    @Test
    void doesNotOverflow() {
        assertThatThrownBy(() -> new Stock(Integer.MAX_VALUE, 0).adjust(1)).isInstanceOf(BusinessRuleException.class);
    }
}
