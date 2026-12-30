package com.ppossatto.customer.domain.model;

import java.util.Arrays;
import java.util.HexFormat;
import java.util.Optional;

/** The files that a document can be. */
public enum FileType {
    PDF("application/pdf", "pdf", "255044462d"),
    JPEG("image/jpeg", "jpg", "ffd8ff"),
    PNG("image/png", "png", "89504e470d0a1a0a");

    /** How many bytes of the file "of" needs. */
    public static final int SIGNATURE_LENGTH = 8;

    private final String contentType;
    private final String extension;
    private final String signature;

    FileType(String contentType, String extension, String signature) {
        this.contentType = contentType;
        this.extension = extension;
        this.signature = signature;
    }

    /** From the content, because anyone can write any name and any content type. Empty for any other file. */
    public static Optional<FileType> of(byte[] firstBytes) {
        String start = HexFormat.of().formatHex(firstBytes);
        return Arrays.stream(values())
                .filter(type -> start.startsWith(type.signature))
                .findFirst();
    }

    public String contentType() {
        return contentType;
    }

    public String extension() {
        return extension;
    }
}
