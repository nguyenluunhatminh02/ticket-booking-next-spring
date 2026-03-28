package com.minh.ticket_booking.auth.security;

import com.minh.ticket_booking.auth.entity.User;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Getter
@JsonIgnoreProperties(ignoreUnknown = true)
public class UserPrincipal implements UserDetails {

    private final UUID id;
    private final String email;
    private final String password;
    private final String firstName;
    private final String lastName;
    private final boolean enabled;
    private final boolean emailVerified;
    private final boolean accountNonLocked;
    private final boolean mfaEnabled;
    private final Collection<? extends GrantedAuthority> authorities;

    @JsonCreator
    public UserPrincipal(
            @JsonProperty("id") UUID id,
            @JsonProperty("email") String email,
            @JsonProperty("password") String password,
            @JsonProperty("firstName") String firstName,
            @JsonProperty("lastName") String lastName,
            @JsonProperty("enabled") boolean enabled,
            @JsonProperty("emailVerified") boolean emailVerified,
            @JsonProperty("accountNonLocked") boolean accountNonLocked,
            @JsonProperty("mfaEnabled") boolean mfaEnabled,
            @JsonProperty("authorities") Collection<? extends GrantedAuthority> authorities) {
        this.id = id;
        this.email = email;
        this.password = password;
        this.firstName = firstName;
        this.lastName = lastName;
        this.enabled = enabled;
        this.emailVerified = emailVerified;
        this.accountNonLocked = accountNonLocked;
        this.mfaEnabled = mfaEnabled;
        this.authorities = authorities;
    }

    public static UserPrincipal create(User user) {
        Set<GrantedAuthority> authorities = new HashSet<>();
        user.getRoles().forEach(role -> {
            String roleName = role.getName().toUpperCase();
            // Avoid double ROLE_ prefix (role names already stored as ROLE_ADMIN, ROLE_USER)
            if (!roleName.startsWith("ROLE_")) {
                roleName = "ROLE_" + roleName;
            }
            authorities.add(new SimpleGrantedAuthority(roleName));
            role.getPermissions().forEach(permission ->
                authorities.add(new SimpleGrantedAuthority(permission.getName()))
            );
        });
        return new UserPrincipal(user.getId(), user.getEmail(), user.getPassword(),
                user.getFirstName(), user.getLastName(), user.isEnabled(),
                user.isEmailVerified(), !user.isAccountLocked(), user.isMfaEnabled(), authorities);
    }

    @JsonIgnore
    @Override
    public String getUsername() { return email; }

    @Override
    public String getPassword() { return password; }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() { return authorities; }

    @JsonIgnore
    @Override
    public boolean isAccountNonExpired() { return true; }

    @Override
    public boolean isAccountNonLocked() { return accountNonLocked; }

    @JsonIgnore
    @Override
    public boolean isCredentialsNonExpired() { return true; }

    @Override
    public boolean isEnabled() { return enabled; }

    @JsonIgnore
    public String getFullName() { return firstName + " " + lastName; }

    public boolean hasRole(String role) {
        String roleAuthority = role.startsWith("ROLE_") ? role : "ROLE_" + role;
        return authorities.stream().anyMatch(auth -> auth.getAuthority().equals(roleAuthority));
    }

    public boolean hasPermission(String permission) {
        return authorities.stream().anyMatch(auth -> auth.getAuthority().equals(permission));
    }

    @JsonIgnore
    public Set<String> getRoleNames() {
        return authorities.stream().map(GrantedAuthority::getAuthority)
                .filter(auth -> auth.startsWith("ROLE_")).map(auth -> auth.substring(5)).collect(Collectors.toSet());
    }

    /**
     * Create a lightweight User entity populated with principal fields.
     * Use this instead of manually creating incomplete User objects in controllers.
     */
    public User toUser() {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        return user;
    }
}
