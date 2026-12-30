package com.ppossatto.customer.domain.port.in;

import com.ppossatto.customer.domain.model.ApplicationSearch;
import com.ppossatto.customer.domain.model.ApplicationSummary;
import com.ppossatto.customer.domain.model.Page;
import com.ppossatto.customer.domain.model.SentApplication;
import java.util.UUID;

/** For the admin. A draft does not exist here, because the customer did not send it. */
public interface FindSellerApplicationsUseCase {

    /** The last ones sent are first. */
    Page<ApplicationSummary> search(ApplicationSearch search);

    SentApplication find(UUID sellerId);
}
