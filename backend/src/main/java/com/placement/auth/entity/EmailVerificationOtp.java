package com.placement.auth.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Stores hashed 6-digit email OTP verification state, attempt counters, and resend rate limits per student user.
 */
@Entity
@Table(
        name = "email_verification_otps",
        indexes = {
                @Index(name = "uk_email_verification_otps_user", columnList = "user_id", unique = true)
        }
)
@Getter
@Setter
@NoArgsConstructor
public class EmailVerificationOtp {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "otp_hash", length = 64)
    private String otpHash;

    @Column(name = "otp_salt", length = 32)
    private String otpSalt;

    private Instant expiresAt;

    @Column(nullable = false)
    private int attemptCount = 0;

    @Column(nullable = false)
    private int resendCount = 0;

    private Instant resendWindowStart;

    private Instant lastSentAt;

    private Instant verifiedAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}
