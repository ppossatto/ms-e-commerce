package com.ppossatto.catalog.domain.model;

/**
 * @param onHand units in the warehouse
 * @param reserved units of orders not paid yet
 */
public record Stock(int onHand, int reserved) {

    public int available() {
        return onHand - reserved;
    }
}
