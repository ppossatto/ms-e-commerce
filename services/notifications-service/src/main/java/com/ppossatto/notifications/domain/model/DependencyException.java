package com.ppossatto.notifications.domain.model;

/**
 * Something this service depends on failed: another service, the database, a third-party API...
 * Outbound adapters throw it, so the error responses can tell it from a bug of this service (ADR 0016).
 */
public class DependencyException extends RuntimeException {

    public enum Kind {
        /** It could not be reached or refused the call. Trying again later can work. */
        UNAVAILABLE,
        /** It did not answer in time. The operation may have been done. */
        TIMEOUT,
        /** It answered, but with an error of its own or with something that cannot be understood. */
        INVALID_RESPONSE
    }

    private final String dependency;
    private final Kind kind;

    /**
     * @param dependency logical name, in lowercase and never with data of the request: catalog, database, stripe...
     */
    public DependencyException(String dependency, Kind kind, Throwable cause) {
        super("Dependency failed: " + dependency + " (" + kind + ")", cause);
        this.dependency = dependency;
        this.kind = kind;
    }

    public String dependency() {
        return dependency;
    }

    public Kind kind() {
        return kind;
    }
}
