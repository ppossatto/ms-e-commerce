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

    private static final String SPAIN = "ES";
    // The first two digits are the province, from 01 to 52
    private static final String SPANISH_POSTAL_CODE = "(0[1-9]|[1-4]\\d|5[0-2])\\d{3}";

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
        if (!SPAIN.equals(country)) {
            throw new BusinessRuleException("The store only ships to Spain");
        }
        if (!postalCode.matches(SPANISH_POSTAL_CODE)) {
            throw new BusinessRuleException("The postal code does not exist in Spain");
        }
    }
}
