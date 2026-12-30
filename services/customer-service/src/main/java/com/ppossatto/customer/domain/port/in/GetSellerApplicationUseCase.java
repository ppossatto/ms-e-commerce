package com.ppossatto.customer.domain.port.in;

import com.ppossatto.customer.domain.model.SellerApplication;
import java.util.UUID;

public interface GetSellerApplicationUseCase {

    /** An empty draft when the customer never started one. */
    SellerApplication get(UUID sellerId);
}
