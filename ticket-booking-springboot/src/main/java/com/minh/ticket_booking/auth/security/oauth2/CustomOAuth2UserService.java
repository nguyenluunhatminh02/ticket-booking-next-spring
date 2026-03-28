package com.minh.ticket_booking.auth.security.oauth2;

import com.minh.ticket_booking.auth.entity.OAuthAccount;
import com.minh.ticket_booking.auth.entity.Role;
import com.minh.ticket_booking.auth.entity.User;
import com.minh.ticket_booking.auth.repository.OAuthAccountRepository;
import com.minh.ticket_booking.auth.repository.RoleRepository;
import com.minh.ticket_booking.auth.repository.UserRepository;
import com.minh.ticket_booking.auth.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final OAuthAccountRepository oAuthAccountRepository;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oAuth2User = super.loadUser(userRequest);
        String provider = userRequest.getClientRegistration().getRegistrationId();
        Map<String, Object> attributes = oAuth2User.getAttributes();
        OAuth2UserInfo userInfo = OAuth2UserInfoFactory.getOAuth2UserInfo(provider, attributes);
        User user = processUserFromOAuth(provider, attributes);
        return new CustomOAuth2User(user, attributes, userInfo.getNameAttributeKey());
    }

    /**
     * Shared user processing logic: finds or creates a User entity from OAuth attributes.
     * Used by both OAuth2 (GitHub) and OIDC (Google, Microsoft) flows.
     */
    @Transactional
    public User processUserFromOAuth(String provider, Map<String, Object> attributes) {
        OAuth2UserInfo userInfo = OAuth2UserInfoFactory.getOAuth2UserInfo(provider, attributes);
        if (userInfo.getEmail() == null || userInfo.getEmail().isEmpty()) {
            throw new OAuth2AuthenticationException("Email not found from OAuth2 provider");
        }
        String email = userInfo.getEmail().toLowerCase();
        String providerId = userInfo.getId();
        Optional<OAuthAccount> existingOAuth = oAuthAccountRepository.findByProviderAndProviderUserId(provider, providerId);
        User user;
        if (existingOAuth.isPresent()) {
            user = existingOAuth.get().getUser();
            updateOAuthAccount(existingOAuth.get(), userInfo);
        } else {
            Optional<User> existingUser = userRepository.findByEmail(email);
            if (existingUser.isPresent()) {
                user = existingUser.get();
                createOAuthAccount(user, provider, providerId, userInfo);
                auditLogService.log(user.getId(), "OAUTH_LINKED", "OAuth account linked: " + provider, null);
            } else {
                user = createUserFromOAuth(userInfo, provider, providerId);
                auditLogService.log(user.getId(), "USER_REGISTERED_OAUTH", "User registered via OAuth: " + provider, null);
            }
        }
        user.updateLastLogin();
        userRepository.save(user);
        return user;
    }

    private User createUserFromOAuth(OAuth2UserInfo userInfo, String provider, String providerId) {
        Role userRole = roleRepository.findByName("USER").orElseThrow(() -> new RuntimeException("Default role not found"));
        User user = User.builder().email(userInfo.getEmail().toLowerCase()).firstName(userInfo.getFirstName())
                .lastName(userInfo.getLastName()).profilePicture(userInfo.getImageUrl())
                .roles(new HashSet<>(Set.of(userRole))).enabled(true).emailVerified(true)
                .accountLocked(false).mfaEnabled(false).build();
        user = userRepository.save(user);
        createOAuthAccount(user, provider, providerId, userInfo);
        return user;
    }

    private void createOAuthAccount(User user, String provider, String providerId, OAuth2UserInfo userInfo) {
        OAuthAccount account = OAuthAccount.builder().user(user).provider(provider).providerUserId(providerId)
                .email(userInfo.getEmail()).name(userInfo.getName()).imageUrl(userInfo.getImageUrl()).build();
        oAuthAccountRepository.save(account);
    }

    private void updateOAuthAccount(OAuthAccount account, OAuth2UserInfo userInfo) {
        account.setName(userInfo.getName());
        account.setImageUrl(userInfo.getImageUrl());
        oAuthAccountRepository.save(account);
    }
}
