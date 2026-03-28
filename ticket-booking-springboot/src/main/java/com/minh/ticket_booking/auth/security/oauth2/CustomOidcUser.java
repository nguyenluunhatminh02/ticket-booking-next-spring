package com.minh.ticket_booking.auth.security.oauth2;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

public class CustomOidcUser extends DefaultOidcUser {

    private final UserPrincipal userPrincipal;

    public CustomOidcUser(User user, OidcUser oidcUser) {
        super(UserPrincipal.create(user).getAuthorities(), oidcUser.getIdToken(), oidcUser.getUserInfo());
        this.userPrincipal = UserPrincipal.create(user);
    }

    public UserPrincipal getUserPrincipal() {
        return userPrincipal;
    }
}
