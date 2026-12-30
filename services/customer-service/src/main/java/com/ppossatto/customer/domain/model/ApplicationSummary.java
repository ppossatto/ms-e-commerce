package com.ppossatto.customer.domain.model;

import java.time.Instant;
import java.util.UUID;

/** @param id of the applicant */
public record ApplicationSummary(
        UUID id, String storeName, String legalName, Nif nif, ApplicationStatus status, Instant submittedAt) {}
