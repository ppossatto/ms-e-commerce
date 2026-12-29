package com.ppossatto.notifications.domain.model;

/** What the caller asked for does not exist, or the caller may not see it: 404. The caller reads the message. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
