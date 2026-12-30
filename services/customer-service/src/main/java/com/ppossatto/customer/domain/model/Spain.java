package com.ppossatto.customer.domain.model;

/** The store works only in Spain in V1. */
final class Spain {

    private static final String CODE = "ES";
    // The first two digits are the province, from 01 to 52
    private static final String POSTAL_CODE = "(0[1-9]|[1-4]\\d|5[0-2])\\d{3}";

    private Spain() {}

    static void check(String country, String postalCode, String messageForOthers) {
        if (!CODE.equals(country)) {
            throw new BusinessRuleException(messageForOthers);
        }
        if (!postalCode.matches(POSTAL_CODE)) {
            throw new BusinessRuleException("The postal code does not exist in Spain");
        }
    }
}
