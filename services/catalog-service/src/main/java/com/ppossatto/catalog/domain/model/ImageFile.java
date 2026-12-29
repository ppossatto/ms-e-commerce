package com.ppossatto.catalog.domain.model;

import java.io.IOException;
import java.io.InputStream;

/**
 * The content of an uploaded image. It is never whole in memory.
 *
 * @param size in bytes
 */
public record ImageFile(long size, Content content) {

    @FunctionalInterface
    public interface Content {

        /** From the first byte, every time. */
        InputStream open() throws IOException;
    }
}
