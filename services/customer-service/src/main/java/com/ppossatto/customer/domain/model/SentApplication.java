package com.ppossatto.customer.domain.model;

import java.util.List;

/**
 * An application as the admin sees it. A draft is not one of them.
 *
 * @param history the oldest change first
 */
public record SentApplication(Applicant applicant, SellerApplication application, List<StatusChange> history) {}
