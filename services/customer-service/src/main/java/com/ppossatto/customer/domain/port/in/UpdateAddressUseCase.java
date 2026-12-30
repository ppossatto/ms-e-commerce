package com.ppossatto.customer.domain.port.in;

import com.ppossatto.customer.domain.model.Address;
import com.ppossatto.customer.domain.model.SavedAddress;
import java.util.UUID;

public interface UpdateAddressUseCase {

    SavedAddress update(UUID customerId, UpdateAddressCommand command);

    /**
     * @param version the one that the customer read
     * @param makeDefault false does not change the default address
     */
    record UpdateAddressCommand(UUID id, Address address, long version, boolean makeDefault) {}
}
