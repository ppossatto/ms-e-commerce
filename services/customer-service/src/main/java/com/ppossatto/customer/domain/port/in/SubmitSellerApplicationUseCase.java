package com.ppossatto.customer.domain.port.in;

import com.ppossatto.customer.domain.model.Applicant;
import com.ppossatto.customer.domain.model.Company;
import com.ppossatto.customer.domain.model.SellerApplication;

public interface SubmitSellerApplicationUseCase {

    /** Also to send a rejected application again. */
    SellerApplication submit(Applicant applicant, Company company, boolean acceptsTerms);
}
