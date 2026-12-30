package com.ppossatto.customer.adapter.in.web;

import com.ppossatto.customer.domain.model.Applicant;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Who sent the request. The interfaces generated from the contract have no parameter for it. */
@Component
class CurrentUser {

    /** The Keycloak "sub" (ADR 0005). Only for the paths that need login. */
    UUID id() {
        return UUID.fromString(
                SecurityContextHolder.getContext().getAuthentication().getName());
    }

    /** The name and the email are only in the token (ADR 0006). */
    Applicant applicant() {
        Jwt token = (Jwt) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return new Applicant(id(), token.getClaimAsString("name"), token.getClaimAsString("email"));
    }
}
