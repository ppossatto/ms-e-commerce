package com.ppossatto.customer.domain.port.in;

import java.util.UUID;

public interface DeleteAddressUseCase {

    void delete(UUID customerId, UUID addressId);
}
