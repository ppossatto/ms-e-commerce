package com.ppossatto.catalog.domain.model;

/**
 * @param onHand units in the warehouse
 * @param reserved units of orders not paid yet
 */
public record Stock(int onHand, int reserved) {

    public int available() {
        return onHand - reserved;
    }

    /** Keeps units for an order. */
    public Stock reserve(int quantity) {
        if (quantity > available()) {
            throw new IllegalArgumentException("Only " + available() + " units are available");
        }
        return new Stock(onHand, reserved + quantity);
    }

    /** The order will not be paid: its units can be sold again. */
    public Stock release(int quantity) {
        return new Stock(onHand, reserved - quantity);
    }

    /** The order was paid: its reserved units leave the warehouse. */
    public Stock sell(int quantity) {
        return new Stock(onHand - quantity, reserved - quantity);
    }

    /** A paid order was cancelled before it was shipped: its units come back. */
    public Stock restock(int quantity) {
        return adjust(quantity);
    }

    /** @param delta units to add, or to remove when negative */
    public Stock adjust(int delta) {
        long changed = (long) onHand + delta;
        if (changed < reserved) {
            throw new BusinessRuleException(
                    reserved == 0
                            ? "There are only " + onHand + " units"
                            : "The stock cannot be lower than the " + reserved + " reserved units");
        }
        if (changed > Integer.MAX_VALUE) {
            throw new BusinessRuleException("Too many units");
        }
        return new Stock((int) changed, reserved);
    }
}
