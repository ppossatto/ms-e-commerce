package com.ppossatto.customer.domain.model;

/** @param country ISO 3166-1 alpha-2 */
public record CompanyAddress(String street, String postalCode, String city, String province, String country) {

    public CompanyAddress {
        street = street.strip();
        postalCode = postalCode.strip();
        city = city.strip();
        province = province.strip();
    }
}
