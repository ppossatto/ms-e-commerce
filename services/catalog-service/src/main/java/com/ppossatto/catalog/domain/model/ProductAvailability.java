package com.ppossatto.catalog.domain.model;

import java.util.UUID;

/** @param available 0 also when the product does not exist or is not in the store */
public record ProductAvailability(UUID productId, int available) {}
