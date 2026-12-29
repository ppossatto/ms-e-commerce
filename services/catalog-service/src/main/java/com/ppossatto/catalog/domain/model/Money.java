package com.ppossatto.catalog.domain.model;

/** @param amount in cents (ADR 0004) */
public record Money(long amount, String currency) {

    public Money {
        if (amount < 0) {
            throw new IllegalArgumentException("amount is negative");
        }
        if (!"EUR".equals(currency)) {
            throw new BusinessRuleException("The only accepted currency is EUR");
        }
    }
}
