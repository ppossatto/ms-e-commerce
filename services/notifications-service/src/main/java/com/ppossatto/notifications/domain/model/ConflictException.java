package com.ppossatto.notifications.domain.model;

/** The change conflicts with the current state: old version, repeated SKU... 409. The caller reads the message. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
