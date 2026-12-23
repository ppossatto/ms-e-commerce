package com.ppossatto.notifications.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

class UnhandledErrorFilterTest {

    MockHttpServletRequest request = new MockHttpServletRequest();
    MockHttpServletResponse response = new MockHttpServletResponse();
    AuthenticationServiceException error = new AuthenticationServiceException("Keycloak is down");
    FilterChain failingChain = (req, res) -> {
        throw error;
    };

    HandlerExceptionResolver resolver = mock(HandlerExceptionResolver.class);
    UnhandledErrorFilter filter = new UnhandledErrorFilter(resolver);

    @Test
    void handsTheErrorOfAFilterToTheExceptionHandler() {
        given(resolver.resolveException(request, response, null, error)).willReturn(new ModelAndView());

        assertThatCode(() -> filter.doFilter(request, response, failingChain)).doesNotThrowAnyException();
    }

    @Test
    void throwsTheErrorAgainWhenNobodyHandlesIt() {
        assertThatThrownBy(() -> filter.doFilter(request, response, failingChain))
                .isSameAs(error);
    }
}
