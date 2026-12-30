package com.ppossatto.customer.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class UploadedFileTest {

    @ParameterizedTest
    @CsvSource({"nif.pdf, nif.pdf", "C:\\docs\\nif.pdf, nif.pdf", "../../etc/nif.pdf, nif.pdf"})
    void keepsOnlyTheNameOfTheFile(String sent, String name) {
        assertThat(named(sent)).isEqualTo(name);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "folder/"})
    void hasAlwaysAName(String sent) {
        assertThat(named(sent)).isEqualTo("document");
    }

    @Test
    void aLongNameKeepsItsEnd() {
        assertThat(named("a".repeat(300) + ".pdf")).hasSize(255).endsWith("a.pdf");
    }

    private static String named(String sent) {
        return new UploadedFile(sent, 1, InputStream::nullInputStream).name();
    }
}
