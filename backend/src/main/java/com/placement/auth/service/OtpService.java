package com.placement.auth.service;

import com.placement.auth.dto.EmailVerificationResponse;
import com.placement.auth.dto.ResendOtpResponse;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.config.OtpProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Coordinates transactional OTP persistence with external SMTP email delivery
 * so DB locks are never held across network I/O and failed sends remain safely retryable.
 */
@Service
@RequiredArgsConstructor
public class OtpService {

    private final OtpPersistenceService otpPersistenceService;
    private final OtpEmailService otpEmailService;
    private final OtpProperties otpProperties;

    public PendingRegistrationOutcome registerPendingStudentAndSendOtp(
            String fullName,
            String normalizedEmail,
            String encodedPassword,
            Institution institution,
            DepartmentBranch branch
    ) {
        OtpPersistenceService.IssuedOtpResult issued;
        try {
            issued = otpPersistenceService.createPendingStudentAndIssueOtp(
                    fullName,
                    normalizedEmail,
                    encodedPassword,
                    institution,
                    branch
            );
        } catch (DuplicateResourceException ex) {
            Instant fallbackExpiry = Instant.now().plusSeconds(otpProperties.getExpiryMinutes() * 60L);
            return new PendingRegistrationOutcome(null, fallbackExpiry);
        }

        if (!issued.eligible()) {
            Instant fallbackExpiry = Instant.now().plusSeconds(otpProperties.getExpiryMinutes() * 60L);
            return new PendingRegistrationOutcome(null, fallbackExpiry);
        }

        try {
            otpEmailService.sendVerificationOtp(issued.user(), issued.rawOtp());
        } catch (RuntimeException ex) {
            otpPersistenceService.clearFailedDeliverySendState(issued.user().getId(), issued.sentAt(), null);
            throw ex;
        }

        return new PendingRegistrationOutcome(issued.user(), issued.expiresAt());
    }

    public EmailVerificationResponse verifyEmailOtp(String email, String otp) {
        return otpPersistenceService.verifyOtp(email, otp);
    }

    public ResendOtpResponse resendOtp(String email) {
        OtpPersistenceService.IssuedOtpResult prepared = otpPersistenceService.prepareResendOtp(email);
        if (!prepared.eligible()) {
            return ResendOtpResponse.builder()
                    .sent(true)
                    .cooldownSeconds(otpProperties.getResendCooldownSeconds())
                    .build();
        }

        try {
            otpEmailService.sendVerificationOtp(prepared.user(), prepared.rawOtp());
        } catch (RuntimeException ex) {
            otpPersistenceService.clearFailedDeliverySendState(
                    prepared.user().getId(),
                    prepared.sentAt(),
                    prepared.priorState()
            );
            throw ex;
        }

        return ResendOtpResponse.builder()
                .sent(true)
                .expiresAt(prepared.expiresAt())
                .cooldownSeconds(otpProperties.getResendCooldownSeconds())
                .build();
    }

    public record PendingRegistrationOutcome(User user, Instant expiresAt) {
    }
}
