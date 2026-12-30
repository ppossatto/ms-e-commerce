package com.ppossatto.customer.domain.model;

public enum ApplicationStatus {
    /** Not sent yet. It can already have documents. */
    DRAFT,
    SUBMITTED,
    APPROVED,
    /** The customer can correct it and send it again. */
    REJECTED
}
