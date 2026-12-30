package com.ppossatto.customer.domain.model;

import java.time.Instant;

/**
 * @param objectKey where the file is in the storage
 * @param size in bytes
 */
public record ApplicationDocument(
        DocumentType type, String objectKey, String fileName, long size, Instant uploadedAt) {}
