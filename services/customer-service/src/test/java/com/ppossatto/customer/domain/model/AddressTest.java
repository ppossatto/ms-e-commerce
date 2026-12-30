package com.ppossatto.customer.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AddressTest {

    @Test
    void removesTheSpacesThatSayNothing() {
        Address address = new Address(
                " Home ", " Carla ", "+34 600 000 000", " Mayor 12 ", "  ", " 28013 ", " Madrid ", " Madrid ", "ES");

        assertThat(address)
                .isEqualTo(new Address(
                        "Home", "Carla", "+34600000000", "Mayor 12", null, "28013", "Madrid", "Madrid", "ES"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"01001", "28013", "52006"})
    void shipsToEveryProvinceOfSpain(String postalCode) {
        assertThatCode(() -> address("ES", postalCode).checkDelivery()).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"00100", "53001", "2801", "280130", "ABCDE"})
    void rejectsAPostalCodeThatDoesNotExist(String postalCode) {
        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(() -> address("ES", postalCode).checkDelivery());
    }

    @Test
    void doesNotShipToOtherCountries() {
        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(() -> address("PT", "28013").checkDelivery())
                .withMessage("The store only ships to Spain");
    }

    private static Address address(String country, String postalCode) {
        return new Address("Home", "Carla", "+34600000000", "Mayor 12", null, postalCode, "Madrid", "Madrid", country);
    }
}
