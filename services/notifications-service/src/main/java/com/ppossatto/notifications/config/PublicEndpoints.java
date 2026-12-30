package com.ppossatto.notifications.config;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;

/** Paths of this service that need no login, as in its contract ("security: []"). All the others need a role. */
final class PublicEndpoints {

    private PublicEndpoints() {}

    // Example: auth.requestMatchers(HttpMethod.GET, "/api/v1/products").permitAll();
    static void permit(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
        // Nothing is public yet
    }
}
