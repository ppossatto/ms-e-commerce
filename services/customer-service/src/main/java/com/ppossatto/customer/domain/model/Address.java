package com.ppossatto.customer.domain.model;

/**
 * Where an order can be delivered.
 *
 * @param name the name that the customer gives it, for example "Home"
 * @param fullName who receives the order
 * @param phone without spaces
 * @param floorDoor null when it has none
 * @param country ISO 3166-1 alpha-2
 */
public record Address(
        String name,
        String fullName,
        String phone,
        String street,
        String floorDoor,
        String postalCode,
        String city,
        String province,
        String country) {

    public Address {
        name = name.strip();
        fullName = fullName.strip();
        phone = phone.replace(" ", "");
        street = street.strip();
        floorDoor = floorDoor == null || floorDoor.isBlank() ? null : floorDoor.strip();
        postalCode = postalCode.strip();
        city = city.strip();
        province = province.strip();
    }

    /** Not in the constructor: an address that is already saved can always be read. */
    public void checkDelivery() {
        Spain.check(country, postalCode, "The store only ships to Spain");
    }
}
