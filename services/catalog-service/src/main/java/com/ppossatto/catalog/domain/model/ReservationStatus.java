package com.ppossatto.catalog.domain.model;

public enum ReservationStatus {
    /** The order is not paid yet. */
    PENDING,
    /** Paid: the units left the warehouse. */
    CONFIRMED,
    /** Cancelled or expired. It never changes again. */
    RELEASED
}
