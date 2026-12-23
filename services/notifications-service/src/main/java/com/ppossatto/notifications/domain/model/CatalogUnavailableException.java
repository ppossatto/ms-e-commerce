package com.ppossatto.notifications.domain.model;

/** The catalog did not answer, so it is not known whether the SKU exists. Trying again later can work. */
public class CatalogUnavailableException extends RuntimeException {

    public CatalogUnavailableException(Throwable cause) {
        super("The catalog is not available. Try again later.", cause);
    }
}
