package com.ppossatto.customer.adapter.in.web;

import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Who sent the request. The interfaces generated from the contract have no parameter for it. */
@Component
class CurrentUser {

    /** The Keycloak "sub" (ADR 0005). Only for the paths that need login. */
    UUID id() {
        return UUID.fromString(
                SecurityContextHolder.getContext().getAuthentication().getName());
    }
}
