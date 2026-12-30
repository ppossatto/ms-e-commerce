package com.ppossatto.customer.domain.port.in;

import java.util.UUID;

public interface SetDefaultAddressUseCase {

    void setDefault(UUID customerId, UUID addressId);
}
