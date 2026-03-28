package com.minh.ticket_booking.auth.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AuthResponse {
    private String accessToken;
    private String refreshToken;
    private String tokenType;
    private long expiresIn;
    private UserInfo user;
    private boolean mfaRequired;
    private String mfaToken;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserInfo {
        private String id;
        private String email;
        private String firstName;
        private String lastName;
        private String profilePicture;
        private Set<String> roles;
        private boolean mfaEnabled;
    }

    public static AuthResponse of(String accessToken, String refreshToken, long expiresIn, UserInfo user) {
        return AuthResponse.builder().accessToken(accessToken).refreshToken(refreshToken).tokenType("Bearer").expiresIn(expiresIn).user(user).mfaRequired(false).build();
    }

    public static AuthResponse mfaRequired(String mfaToken) {
        return AuthResponse.builder().mfaRequired(true).mfaToken(mfaToken).build();
    }
}
