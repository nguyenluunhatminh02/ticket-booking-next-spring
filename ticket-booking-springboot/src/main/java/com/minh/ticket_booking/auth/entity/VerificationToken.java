package com.minh.ticket_booking.auth.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

import com.minh.ticket_booking.auth.entity.enums.TokenType;

@Entity
@Table(name = "verification_tokens")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VerificationToken {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "token_hash", nullable = false, unique = true)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TokenType type;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    @Builder.Default
    private boolean used = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }

    // Builder helpers
    public static class VerificationTokenBuilder {
        public VerificationTokenBuilder token(String rawToken) {
            this.tokenHash = rawToken; // In production, hash this
            return this;
        }

        public VerificationTokenBuilder tokenType(TokenType type) {
            this.type = type;
            return this;
        }

        public VerificationTokenBuilder userId(UUID userId) {
            User user = new User();
            user.setId(userId);
            this.user = user;
            return this;
        }
    }
}