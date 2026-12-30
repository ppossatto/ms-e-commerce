package com.ppossatto.customer.domain.model;

import java.util.UUID;

/** Who sends the application, as the token says. */
public record Applicant(UUID id, String name, String email) {}
