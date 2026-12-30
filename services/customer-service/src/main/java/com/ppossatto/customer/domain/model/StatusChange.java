package com.ppossatto.customer.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * @param changedBy the applicant or an admin
 * @param reason only of a rejection
 */
public record StatusChange(ApplicationStatus status, UUID changedBy, String reason, Instant changedAt) {}
