package com.minh.ticket_booking.auth.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "mfa_secrets")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MfaSecret {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "secret", nullable = false)
    private String secretEncrypted;

    @Column(nullable = false)
    @Builder.Default
    private boolean enabled = false;

    @Column(name = "backup_codes", columnDefinition = "TEXT")
    private String backupCodesEncrypted;

    @Column(name = "verified", nullable = false)
    @Builder.Default
    private boolean verified = false;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
        updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    // Convenience getters/setters for service layer
    public String getSecret() {
        return secretEncrypted;
    }

    public void setSecret(String secret) {
        this.secretEncrypted = secret;
    }

    public static class MfaSecretBuilder {
        public MfaSecretBuilder secret(String secret) {
            this.secretEncrypted = secret;
            return this;
        }

        public MfaSecretBuilder userId(UUID userId) {
            User user = new User();
            user.setId(userId);
            this.user = user;
            return this;
        }
    }
}