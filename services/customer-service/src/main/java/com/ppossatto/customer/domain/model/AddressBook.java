package com.ppossatto.customer.domain.model;

import java.util.List;
import java.util.UUID;

/**
 * The saved addresses of one customer. If there are any, one of them is the default.
 *
 * @param addresses the default one first, and then the newest ones
 */
public record AddressBook(List<SavedAddress> addresses) {

    static final int LIMIT = 6;

    public boolean isEmpty() {
        return addresses.isEmpty();
    }

    public void checkSpace() {
        if (addresses.size() >= LIMIT) {
            throw new BusinessRuleException("You can save " + LIMIT + " addresses. Delete one first.");
        }
    }

    /** An address of someone else is not here, so it does not exist for this customer (ADR 0005). */
    public SavedAddress get(UUID id) {
        return addresses.stream()
                .filter(address -> address.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Address not found"));
    }

    /** The newest of the others, or null when there are none. */
    public UUID defaultWithout(UUID id) {
        return addresses.stream()
                .map(SavedAddress::id)
                .filter(other -> !other.equals(id))
                .findFirst()
                .orElse(null);
    }
}
