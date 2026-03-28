package com.minh.ticket_booking.auth.security.oauth2;

import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.security.UserPrincipal;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.util.Collection;
import java.util.Map;

public class CustomOAuth2User implements OAuth2User {
    private final UserPrincipal userPrincipal;
    private final Map<String, Object> attributes;
    private final String nameAttributeKey;

    public CustomOAuth2User(User user, Map<String, Object> attributes, String nameAttributeKey) {
        this.userPrincipal = UserPrincipal.create(user);
        this.attributes = attributes;
        this.nameAttributeKey = nameAttributeKey;
    }

    @Override public Map<String, Object> getAttributes() { return attributes; }
    @Override public Collection<? extends GrantedAuthority> getAuthorities() { return userPrincipal.getAuthorities(); }
    @Override public String getName() { return (String) attributes.get(nameAttributeKey); }
    public UserPrincipal getUserPrincipal() { return userPrincipal; }
}
