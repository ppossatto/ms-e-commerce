package com.ppossatto.catalog.domain.model;

import java.util.Arrays;
import java.util.HexFormat;
import java.util.Optional;

/** The images that the store accepts (ADR 0003). */
public enum ImageType {
    JPEG("image/jpeg", "jpg", "ffd8ff"),
    PNG("image/png", "png", "89504e470d0a1a0a"),
    /** "RIFF", the size of the file, "WEBP" */
    WEBP("image/webp", "webp", "52494646........57454250");

    /** How many bytes of the file "of" needs. */
    public static final int SIGNATURE_LENGTH = 12;

    private final String contentType;
    private final String extension;
    private final String signature;

    ImageType(String contentType, String extension, String signature) {
        this.contentType = contentType;
        this.extension = extension;
        this.signature = signature;
    }

    /** From the content, because anyone can write any name and any content type. Empty for any other file. */
    public static Optional<ImageType> of(byte[] firstBytes) {
        String start = HexFormat.of().formatHex(firstBytes);
        return Arrays.stream(values())
                .filter(type -> start.matches(type.signature + ".*"))
                .findFirst();
    }

    public String contentType() {
        return contentType;
    }

    public String extension() {
        return extension;
    }
}
