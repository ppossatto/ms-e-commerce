package com.ppossatto.notifications.adapter.out.thirdparty;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.github.tomakehurst.wiremock.client.BasicCredentials;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.ppossatto.notifications.domain.model.DependencyException;
import com.ppossatto.notifications.domain.model.DependencyException.Kind;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

/** WireMock plays the token endpoint of Keycloak. */
class KeycloakServiceTokenIT {

    @RegisterExtension
    static WireMockExtension keycloak = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    @Test
    void asksForATokenOnceAndKeepsIt() {
        keycloak.stubFor(post("/token").willReturn(token("first", 300)));
        KeycloakServiceToken token = tokenFrom(keycloak.baseUrl());

        assertThat(token.get()).isEqualTo("first");
        assertThat(token.get()).isEqualTo("first");
        keycloak.verify(
                1,
                postRequestedFor(urlEqualTo("/token"))
                        .withBasicAuth(new BasicCredentials("order-service", "secret"))
                        .withRequestBody(containing("grant_type=client_credentials")));
    }

    @Test
    void asksForAnotherOneBeforeItExpires() {
        keycloak.stubFor(post("/token").willReturn(token("old", 30))); // less than the margin of one minute
        KeycloakServiceToken token = tokenFrom(keycloak.baseUrl());
        token.get();
        keycloak.stubFor(post("/token").willReturn(token("new", 300)));

        assertThat(token.get()).isEqualTo("new");
    }

    @Test
    void aWrongSecretIsAnErrorOfThisService() {
        keycloak.stubFor(post("/token").willReturn(json(401, "{\"error\": \"unauthorized_client\"}")));

        assertThatIllegalStateException()
                .isThrownBy(tokenFrom(keycloak.baseUrl())::get)
                .withMessageContaining("CLIENT_SECRET");
    }

    @ParameterizedTest
    @CsvSource({"429, UNAVAILABLE", "503, UNAVAILABLE", "500, INVALID_RESPONSE"})
    void anErrorOfKeycloakIsADependencyError(int status, Kind kind) {
        keycloak.stubFor(post("/token").willReturn(aResponse().withStatus(status)));

        assertFails(tokenFrom(keycloak.baseUrl()), kind);
    }

    @Test
    void doesNotWaitForeverForTheAnswer() {
        keycloak.stubFor(post("/token").willReturn(token("late", 300).withFixedDelay(4000)));

        assertFails(tokenFrom(keycloak.baseUrl()), Kind.TIMEOUT);
    }

    @Test
    void keycloakIsDown() {
        assertFails(tokenFrom("http://localhost:1"), Kind.UNAVAILABLE);
    }

    private static void assertFails(KeycloakServiceToken token, Kind kind) {
        assertThatExceptionOfType(DependencyException.class)
                .isThrownBy(token::get)
                .satisfies(failure -> {
                    assertThat(failure.dependency()).isEqualTo("keycloak");
                    assertThat(failure.kind()).isEqualTo(kind);
                });
    }

    private static KeycloakServiceToken tokenFrom(String keycloakUrl) {
        ClientRegistration client = ClientRegistration.withRegistrationId(KeycloakServiceToken.REGISTRATION)
                .clientId("order-service")
                .clientSecret("secret")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .tokenUri(keycloakUrl + "/token")
                .build();
        InMemoryClientRegistrationRepository clients = new InMemoryClientRegistrationRepository(client);
        return new KeycloakServiceToken(clients, new InMemoryOAuth2AuthorizedClientService(clients));
    }

    private static ResponseDefinitionBuilder token(String value, int expiresIn) {
        return json(200, """
                    {"access_token": "%s", "token_type": "Bearer", "expires_in": %d}
                    """.formatted(value, expiresIn));
    }

    private static ResponseDefinitionBuilder json(int status, String body) {
        return aResponse()
                .withStatus(status)
                .withHeader("Content-Type", "application/json")
                .withBody(body);
    }
}
