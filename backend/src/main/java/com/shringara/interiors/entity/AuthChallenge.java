package com.shringara.interiors.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import java.time.Instant;

@Entity
@Table(name = "auth_challenges", indexes = {
        @Index(name = "idx_auth_challenges_user_purpose", columnList = "user_id,purpose"),
        @Index(name = "idx_auth_challenges_expiry", columnList = "expires_at")
})
public class AuthChallenge {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "challenge_id") private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id", nullable = false) private User user;
    @Column(name = "token_hash", nullable = false, length = 64, columnDefinition = "char(64)") private String tokenHash;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 24) private Purpose purpose;
    @Column(name = "expires_at", nullable = false) private Instant expiresAt;
    @Column(name = "attempt_count", nullable = false) private int attemptCount;
    @Column(name = "used_at") private Instant usedAt;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    protected AuthChallenge() {}
    public AuthChallenge(User user, String tokenHash, Purpose purpose, Instant expiresAt) {
        this.user = user; this.tokenHash = tokenHash; this.purpose = purpose; this.expiresAt = expiresAt;
    }
    public Long getId() { return id; }
    public String getTokenHash() { return tokenHash; }
    public Purpose getPurpose() { return purpose; }
    public Instant getExpiresAt() { return expiresAt; }
    public int getAttemptCount() { return attemptCount; }
    public Instant getUsedAt() { return usedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public User getUser() { return user; }
    public void incrementAttempts() { attemptCount++; }
    public void markUsed(Instant now) { usedAt = now; }
    public enum Purpose { EMAIL_VERIFICATION, PASSWORD_RESET, RESET_AUTH }
}
