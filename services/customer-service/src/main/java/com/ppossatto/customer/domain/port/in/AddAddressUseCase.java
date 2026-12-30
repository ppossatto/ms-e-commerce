package com.ppossatto.customer.domain.port.in;

import com.ppossatto.customer.domain.model.Address;
import com.ppossatto.customer.domain.model.SavedAddress;
import java.util.UUID;

public interface AddAddressUseCase {

    /** The first address is the default, also without makeDefault. */
    SavedAddress add(UUID customerId, Address address, boolean makeDefault);
}
