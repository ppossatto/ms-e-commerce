package com.ppossatto.customer.domain.port.in;

import com.ppossatto.customer.domain.model.AddressBook;
import java.util.UUID;

public interface ListAddressesUseCase {

    AddressBook list(UUID customerId);
}
