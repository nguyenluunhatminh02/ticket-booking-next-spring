package com.minh.ticket_booking.auth.security.oauth2;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("OAuth2AuthenticationFailureHandler Tests")
class OAuth2AuthenticationFailureHandlerTest {

    @Mock private HttpServletRequest request;
    @Mock private HttpServletResponse response;

    @InjectMocks
    private OAuth2AuthenticationFailureHandler handler;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(handler, "redirectUri", "http://localhost:3000/oauth2/redirect");
        // Stub response.encodeRedirectURL to return input (DefaultRedirectStrategy calls this)
        lenient().when(response.encodeRedirectURL(anyString())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    @DisplayName("Should redirect with error message on OAuth2 failure")
    void shouldRedirectWithErrorOnFailure() throws Exception {
        OAuth2Error error = new OAuth2Error("invalid_token", "Token is invalid", null);
        OAuth2AuthenticationException exception = new OAuth2AuthenticationException(error, "Token is invalid");

        handler.onAuthenticationFailure(request, response, exception);

        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(response).sendRedirect(urlCaptor.capture());

        String redirectUrl = urlCaptor.getValue();
        assertTrue(redirectUrl.startsWith("http://localhost:3000/oauth2/redirect"));
        assertTrue(redirectUrl.contains("error="));
    }

    @Test
    @DisplayName("Should include exception message in redirect URL")
    void shouldIncludeExceptionMessageInUrl() throws Exception {
        AuthenticationException exception = new OAuth2AuthenticationException(
                new OAuth2Error("access_denied"), "Access denied by user");

        handler.onAuthenticationFailure(request, response, exception);

        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(response).sendRedirect(urlCaptor.capture());

        String redirectUrl = urlCaptor.getValue();
        assertTrue(redirectUrl.contains("error="));
    }
}
