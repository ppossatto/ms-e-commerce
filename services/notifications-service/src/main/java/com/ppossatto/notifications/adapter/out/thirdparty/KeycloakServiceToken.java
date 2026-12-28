package com.ppossatto.notifications.adapter.out.thirdparty;

import com.ppossatto.notifications.domain.model.DependencyException;
import com.ppossatto.notifications.domain.model.DependencyException.Kind;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.function.Supplier;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.ClientCredentialsOAuth2AuthorizedClientProvider;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.endpoint.RestClientClientCredentialsTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

/**
 * Token of this service for its gRPC calls (ADR 0018). Spring Security keeps it in memory and asks for
 * another one a minute before it expires.
 */
@Component
public class KeycloakServiceToken implements Supplier<String> {

    /** Name of the client in application.yaml: spring.security.oauth2.client.registration. */
    static final String REGISTRATION = "service";

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(1);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(2);

    private static final OAuth2AuthorizeRequest REQUEST = OAuth2AuthorizeRequest.withClientRegistrationId(REGISTRATION)
            .principal(REGISTRATION)
            .build();

    private final OAuth2AuthorizedClientManager clients;

    KeycloakServiceToken(ClientRegistrationRepository registrations, OAuth2AuthorizedClientService tokens) {
        this.clients = clientManager(registrations, tokens);
    }

    @Override
    public String get() {
        try {
            return clients.authorize(REQUEST).getAccessToken().getTokenValue();
        } catch (OAuth2AuthorizationException e) {
            throw translate(e);
        }
    }

    /** ADR 0016. */
    private static RuntimeException translate(OAuth2AuthorizationException e) {
        return switch (NestedExceptionUtils.getMostSpecificCause(e)) {
            case HttpConnectTimeoutException _ -> new DependencyException("keycloak", Kind.UNAVAILABLE, e);
            case HttpTimeoutException _ -> new DependencyException("keycloak", Kind.TIMEOUT, e);
            case IOException _,
                    HttpClientErrorException.TooManyRequests _,
                    HttpServerErrorException.ServiceUnavailable _ ->
                new DependencyException("keycloak", Kind.UNAVAILABLE, e);
            // Wrong client or secret: Keycloak works, the configuration of this service is wrong
            case HttpClientErrorException _, OAuth2AuthorizationException _ ->
                new IllegalStateException("Keycloak rejected the client of this service. Check CLIENT_SECRET", e);
            default -> new DependencyException("keycloak", Kind.INVALID_RESPONSE, e);
        };
    }

    /** The default client of Spring Security waits forever for the answer. This one is the same, with timeouts. */
    private static OAuth2AuthorizedClientManager clientManager(
            ClientRegistrationRepository registrations, OAuth2AuthorizedClientService tokens) {
        JdkClientHttpRequestFactory http = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
        http.setReadTimeout(READ_TIMEOUT);

        RestClientClientCredentialsTokenResponseClient keycloak = new RestClientClientCredentialsTokenResponseClient();
        keycloak.setRestClient(RestClient.builder()
                .requestFactory(http)
                .configureMessageConverters(converters -> converters
                        .addCustomConverter(new FormHttpMessageConverter())
                        .addCustomConverter(new OAuth2AccessTokenResponseHttpMessageConverter()))
                .defaultStatusHandler(new OAuth2ErrorResponseErrorHandler())
                .build());

        ClientCredentialsOAuth2AuthorizedClientProvider provider =
                new ClientCredentialsOAuth2AuthorizedClientProvider();
        provider.setAccessTokenResponseClient(keycloak);

        AuthorizedClientServiceOAuth2AuthorizedClientManager manager =
                new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, tokens);
        manager.setAuthorizedClientProvider(provider);
        return manager;
    }
}
