package com.ppossatto.catalog.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ImageTypeTest {

    @ParameterizedTest
    @CsvSource({"ffd8ffe000104a4649460001, JPEG", "89504e470d0a1a0a0000000d, PNG", "524946461a2b3c4d57454250, WEBP"})
    void isInTheFirstBytes(String firstBytes, ImageType type) {
        assertThat(ImageType.of(HexFormat.of().parseHex(firstBytes))).contains(type);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "474946383961010001008000", // GIF
                "524946461a2b3c4d57415645", // RIFF, but a sound
                "3c73766720786d6c6e733d22", // SVG: it can carry scripts
                "00ffd8ffe000104a46494600" // the signature is not at the beginning
            })
    void anyOtherFileIsNotAnImage(String firstBytes) {
        assertThat(ImageType.of(HexFormat.of().parseHex(firstBytes))).isEmpty();
    }

    @Test
    void anEmptyFileIsNotAnImage() {
        assertThat(ImageType.of(new byte[0])).isEmpty();
    }
}
