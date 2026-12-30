package com.ppossatto.customer.domain.model;

import java.util.List;

/** @param number from 0 */
public record Page<T>(List<T> items, int number, int size, long totalItems) {

    public int totalPages() {
        return Math.toIntExact(Math.ceilDiv(totalItems, size));
    }
}
