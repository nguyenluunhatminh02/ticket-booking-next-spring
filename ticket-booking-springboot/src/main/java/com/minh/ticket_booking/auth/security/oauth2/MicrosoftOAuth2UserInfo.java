package com.minh.ticket_booking.auth.security.oauth2;

import java.util.Map;

public class MicrosoftOAuth2UserInfo extends OAuth2UserInfo {
    public MicrosoftOAuth2UserInfo(Map<String, Object> attributes) { super(attributes); }

    @Override public String getId() { return (String) attributes.get("sub"); }
    @Override public String getName() { return (String) attributes.get("name"); }
    @Override public String getEmail() {
        String email = (String) attributes.get("email");
        return email != null ? email : (String) attributes.get("preferred_username");
    }
    @Override public String getImageUrl() { return null; }
    @Override public String getFirstName() { return (String) attributes.get("given_name"); }
    @Override public String getLastName() { return (String) attributes.get("family_name"); }
    @Override public String getNameAttributeKey() { return "sub"; }
}
