package com.ppossatto.customer.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NifTest {

    @ParameterizedTest
    @ValueSource(
            strings = {
                "B12345674", // these companies end in a digit
                "P1234567D", // these ones in a letter
                "G12345674", // and these ones in any of them
                "G1234567D"
            })
    void acceptsTheControlOfEachKindOfCompany(String nif) {
        assertThatCode(() -> new Nif(nif).check()).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "B12345678", // wrong digit
                "B1234567D", // the letter is right, but not for this kind
                "P12345674",
                "12345678Z", // a person
                "K12345674",
                "B1234567",
                "B123456744",
                ""
            })
    void rejectsTheOthers(String nif) {
        assertThatExceptionOfType(BusinessRuleException.class).isThrownBy(() -> new Nif(nif).check());
    }

    @Test
    void theWayOfWritingItDoesNotMatter() {
        assertThat(new Nif(" b-1234567 4")).isEqualTo(new Nif("B12345674"));
    }
}
