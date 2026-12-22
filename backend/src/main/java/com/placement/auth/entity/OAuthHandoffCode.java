package com.placement.auth.entity;

import com.placement.auth.dto.LoginPortal;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Single-use, short-lived OAuth handoff code persisted only as a SHA-256 hash.
 */
@Entity
@Table(
        name = "oauth_handoff_codes",
        indexes = {
                @Index(name = "uk_oauth_handoff_code_hash", columnList = "code_hash", unique = true),
                @Index(name = "idx_oauth_handoff_user_id", columnList = "user_id"),
                @Index(name = "idx_oauth_handoff_expires_at", columnList = "expires_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class OAuthHandoffCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code_hash", nullable = false, unique = true, length = 64)
    private String codeHash;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "expected_portal", nullable = false, length = 20)
    private LoginPortal expectedPortal;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public boolean isExpired(Instant now) {
        return expiresAt == null || !expiresAt.isAfter(now);
    }

    public boolean isConsumed() {
        return consumedAt != null;
    }
}
