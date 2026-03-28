package com.minh.ticket_booking.auth.security.oauth2;

import java.util.Map;

public class GitHubOAuth2UserInfo extends OAuth2UserInfo {

    public GitHubOAuth2UserInfo(Map<String, Object> attributes) {
        super(attributes);
    }

    @Override
    public String getId() {
        // GitHub returns id as Integer
        Object id = attributes.get("id");
        return id != null ? id.toString() : null;
    }

    @Override
    public String getName() {
        String name = (String) attributes.get("name");
        return name != null ? name : (String) attributes.get("login");
    }

    @Override
    public String getEmail() {
        return (String) attributes.get("email");
    }

    @Override
    public String getImageUrl() {
        return (String) attributes.get("avatar_url");
    }

    @Override
    public String getFirstName() {
        String name = (String) attributes.get("name");
        if (name != null && name.contains(" ")) {
            return name.substring(0, name.indexOf(" "));
        }
        // If name has no space or is null, use login as fallback
        return name != null ? name : (String) attributes.get("login");
    }

    @Override
    public String getLastName() {
        String name = (String) attributes.get("name");
        if (name != null && name.contains(" ")) {
            return name.substring(name.lastIndexOf(" ") + 1);
        }
        return null;
    }

    @Override
    public String getNameAttributeKey() {
        return "id";
    }
}
