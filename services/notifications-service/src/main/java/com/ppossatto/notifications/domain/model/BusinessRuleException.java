package com.ppossatto.notifications.domain.model;

/** The request is valid, but a business rule rejects it: 422. The caller reads the message. */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
