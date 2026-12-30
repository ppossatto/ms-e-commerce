package com.ppossatto.customer.domain.model;

import java.util.UUID;

public record SavedAddress(UUID id, Address address, boolean isDefault, long version) {}
