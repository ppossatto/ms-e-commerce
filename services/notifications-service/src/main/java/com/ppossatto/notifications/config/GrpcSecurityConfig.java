package com.ppossatto.notifications.config;

import com.ppossatto.notifications.adapter.out.thirdparty.KeycloakServiceToken;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.grpc.client.ClientInterceptorFilter;
import org.springframework.grpc.client.GlobalClientInterceptor;
import org.springframework.grpc.client.interceptor.security.BearerTokenAuthenticationInterceptor;
import org.springframework.grpc.server.GlobalServerInterceptor;
import org.springframework.grpc.server.security.AuthenticationProcessInterceptor;
import org.springframework.grpc.server.security.BearerTokenAuthenticationExtractor;
import org.springframework.grpc.server.security.CallContext;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Security of the calls between services (ADR 0018). The calling service sends its own token, and the called
 * one checks which service it is.
 *
 * <p>This class is the same in every service. The allowed callers of each one are in GrpcAccessRules.
 */
@Configuration(proxyBeanMethods = false)
public class GrpcSecurityConfig {

    // ---- Calls to other services

    @Bean
    @GlobalClientInterceptor
    BearerTokenAuthenticationInterceptor serviceTokenInterceptor(KeycloakServiceToken token) {
        return new BearerTokenAuthenticationInterceptor(token);
    }

    /** Spring Boot applies this filter only to the in-memory channels of the fakes: they need no token. */
    @Bean
    ClientInterceptorFilter noTokenForInMemoryServers() {
        return interceptor -> !(interceptor instanceof BearerTokenAuthenticationInterceptor);
    }

    // ---- Calls from other services

    /**
     * Without this bean, Spring Boot accepts any token of the realm, also the ones of the users.
     * It does nothing in a service without a gRPC server.
     */
    @Bean
    @GlobalServerInterceptor
    AuthenticationProcessInterceptor callingServiceInterceptor(JwtDecoder jwtDecoder, GrpcAccessRules rules) {
        AuthorizationManager<CallContext> allowedCallers =
                (authentication, call) -> new AuthorizationDecision(isAllowed(authentication.get(), call, rules));
        return new AuthenticationProcessInterceptor(
                new ProviderManager(new JwtAuthenticationProvider(jwtDecoder)),
                new BearerTokenAuthenticationExtractor(),
                allowedCallers);
    }

    /** "azp" is the Keycloak client that asked for the token. */
    private static boolean isAllowed(Authentication caller, CallContext call, GrpcAccessRules rules) {
        Set<String> allowed = rules.callers().getOrDefault(call.method().getFullMethodName(), Set.of());
        return caller instanceof JwtAuthenticationToken jwt
                && jwt.getToken().getClaimAsString("azp") instanceof String client
                && allowed.contains(client);
    }
}
