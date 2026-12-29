package com.ppossatto.catalog.domain.model;

/**
 * @param onHand units in the warehouse
 * @param reserved units of orders not paid yet
 */
public record Stock(int onHand, int reserved) {

    public int available() {
        return onHand - reserved;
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
