package com.ppossatto.customer.domain.model;

/**
 * The company that wants to sell.
 *
 * @param storeName the name that the customers of the store see
 * @param representative as in the DNI or NIE
 * @param phone without spaces
 */
public record Company(
        String legalName,
        String storeName,
        Nif nif,
        String representative,
        CompanyAddress address,
        String email,
        String phone) {

    public Company {
        legalName = legalName.strip();
        storeName = storeName.strip();
        representative = representative.strip();
        email = email.strip();
        phone = phone.replace(" ", "");
    }

    public void check() {
        nif.check();
        Spain.check(address.country(), address.postalCode(), "Only companies in Spain can sell");
    }
}
