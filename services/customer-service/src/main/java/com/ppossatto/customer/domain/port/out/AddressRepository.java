package com.ppossatto.customer.domain.port.out;

import com.ppossatto.customer.domain.model.Address;
import com.ppossatto.customer.domain.model.AddressBook;
import java.util.UUID;

public interface AddressRepository {

    AddressBook find(UUID customerId);

    /** Like find, but nobody else changes the addresses of this customer until the transaction ends. */
    AddressBook lock(UUID customerId);

    void add(UUID customerId, UUID id, Address address);

    /** Increases the version. */
    void update(UUID customerId, UUID id, Address address);

    /** The default address cannot be deleted: change it first. */
    void delete(UUID customerId, UUID id);

    /** @param addressId null when the customer has no addresses */
    void setDefault(UUID customerId, UUID addressId);
}
