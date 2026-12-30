package com.ppossatto.customer.domain.model;

import java.net.URI;
import java.time.Instant;

/** Who has the link can download the document until it expires. */
public record DocumentLink(URI url, Instant expiresAt) {}
