package com.ppossatto.customer.domain.model;

import java.io.IOException;
import java.io.InputStream;

/**
 * The content is never whole in memory.
 *
 * @param name the one in the computer of the customer, without its folder
 * @param size in bytes
 */
public record UploadedFile(String name, long size, Content content) {

    private static final int MAX_NAME = 255;

    public UploadedFile {
        name = name == null
                ? ""
                : name.replaceAll("^.*[/\\\\]", "").replaceAll("\\p{Cntrl}", "").strip();
        // The end, because the extension is there
        name = name.isEmpty() ? "document" : name.substring(Math.max(0, name.length() - MAX_NAME));
    }

    @FunctionalInterface
    public interface Content {

        /** From the first byte, every time. */
        InputStream open() throws IOException;
    }
}
