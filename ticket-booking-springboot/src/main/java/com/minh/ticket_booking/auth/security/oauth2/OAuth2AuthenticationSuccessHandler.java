package com.minh.ticket_booking.auth.security.oauth2;

import com.minh.ticket_booking.auth.security.JwtTokenProvider;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import com.minh.ticket_booking.auth.service.DeviceService;
import com.minh.ticket_booking.auth.service.TokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class OAuth2AuthenticationSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

    private final JwtTokenProvider jwtTokenProvider;
    private final TokenService tokenService;
    private final DeviceService deviceService;

    @Value("${app.oauth2.redirect-uri:http://localhost:3000/oauth2/redirect}")
    private String redirectUri;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                         Authentication authentication) throws IOException {
        UserPrincipal userPrincipal;
        Object principal = authentication.getPrincipal();

        if (principal instanceof CustomOAuth2User customOAuth2User) {
            userPrincipal = customOAuth2User.getUserPrincipal();
        } else if (principal instanceof CustomOidcUser customOidcUser) {
            userPrincipal = customOidcUser.getUserPrincipal();
        } else {
            log.error("Unexpected principal type: {}", principal.getClass().getName());
            throw new OAuth2AuthenticationException("Unexpected authentication principal type");
        }

        String deviceId = UUID.randomUUID().toString();
        deviceService.registerDevice(userPrincipal.getId(), deviceId, "OAuth Login", "WEB", request);
        String accessToken = jwtTokenProvider.generateAccessToken(userPrincipal, deviceId);
        String refreshToken = jwtTokenProvider.generateRefreshToken(userPrincipal, deviceId);
        tokenService.storeRefreshToken(userPrincipal.getId(), deviceId, refreshToken);
        String targetUrl = UriComponentsBuilder.fromUriString(redirectUri)
                .queryParam("access_token", accessToken).queryParam("refresh_token", refreshToken)
                .queryParam("token_type", "Bearer").queryParam("expires_in", jwtTokenProvider.getAccessTokenExpirationMs() / 1000)
                .build().toUriString();
        getRedirectStrategy().sendRedirect(request, response, targetUrl);
    }
}
