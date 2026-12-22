package com.placement.auth.service;

import com.placement.auth.dto.EmailVerificationResponse;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.EmailVerificationOtp;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.EmailVerificationOtpRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.TooManyRequestsException;
import com.placement.common.util.EmailNormalizer;
import com.placement.config.JwtProperties;
import com.placement.config.OtpConfigurationValidator;
import com.placement.config.OtpProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;

/**
 * Transactional persistence engine for OTP issuance, attempt tracking, resend rate limits,
 * and constant-time verification under pessimistic row locks.
 */
@Service
public class OtpPersistenceService {

    private static final int SALT_BYTES = 16;
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private final UserRepository userRepository;
    private final EmailVerificationOtpRepository otpRepository;
    private final OtpProperties otpProperties;
    private final JwtProperties jwtProperties;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    public OtpPersistenceService(
            UserRepository userRepository,
            EmailVerificationOtpRepository otpRepository,
            OtpProperties otpProperties,
            Clock clock
    ) {
        this(userRepository, otpRepository, otpProperties, null, clock);
    }

    @Autowired
    public OtpPersistenceService(
            UserRepository userRepository,
            EmailVerificationOtpRepository otpRepository,
            OtpProperties otpProperties,
            JwtProperties jwtProperties,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.otpRepository = otpRepository;
        this.otpProperties = otpProperties;
        this.jwtProperties = jwtProperties;
        this.clock = clock;
    }

    @Transactional
    public IssuedOtpResult createPendingStudentAndIssueOtp(
            String fullName,
            String normalizedEmail,
            String encodedPassword,
            Institution institution,
            DepartmentBranch branch
    ) {
        Optional<User> existingOpt = userRepository.findByEmailForUpdate(normalizedEmail);
        if (existingOpt.isPresent()) {
            return IssuedOtpResult.ineligible();
        }

        User user = new User();
        user.setFullName(fullName.trim());
        user.setEmail(normalizedEmail);
        user.setPassword(encodedPassword);
        user.setRole(UserRole.STUDENT);
        user.setInstitution(institution);
        user.setBranch(branch);
        user.setEnabled(true);
        user.setEmailVerified(false);
        user.setEmailVerifiedAt(null);

        User savedUser;
        try {
            savedUser = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException("Duplicate registration race");
        }

        Instant now = clock.instant();
        String rawOtp = generateOtp();
        String saltHex = generateSaltHex();
        String otpHash = computeKeyedHash(savedUser, saltHex, rawOtp);
        Instant expiresAt = now.plus(Duration.ofMinutes(otpProperties.getExpiryMinutes()));

        EmailVerificationOtp otpRecord = new EmailVerificationOtp();
        otpRecord.setUser(savedUser);
        otpRecord.setOtpHash(otpHash);
        otpRecord.setOtpSalt(saltHex);
        otpRecord.setExpiresAt(expiresAt);
        otpRecord.setAttemptCount(0);
        otpRecord.setResendCount(0);
        otpRecord.setResendWindowStart(now);
        otpRecord.setLastSentAt(now);
        otpRecord.setVerifiedAt(null);
        otpRepository.save(otpRecord);

        return new IssuedOtpResult(true, savedUser, rawOtp, expiresAt, now, null);
    }

    @Transactional(noRollbackFor = {TooManyRequestsException.class})
    public IssuedOtpResult prepareResendOtp(String rawEmail) {
        String normalizedEmail = EmailNormalizer.normalize(rawEmail);
        Optional<User> userOpt = userRepository.findByEmailForUpdate(normalizedEmail);
        if (userOpt.isEmpty()) {
            return IssuedOtpResult.ineligible();
        }

        User user = userOpt.get();
        if (user.getRole() != UserRole.STUDENT || user.isEmailVerified()) {
            return IssuedOtpResult.ineligible();
        }

        Instant now = clock.instant();
        EmailVerificationOtp otpRecord = otpRepository.findByUserIdForUpdate(user.getId())
                .orElseGet(() -> {
                    EmailVerificationOtp created = new EmailVerificationOtp();
                    created.setUser(user);
                    return created;
                });

        if (otpRecord.getLastSentAt() != null) {
            long elapsedSeconds = Math.max(0L, Duration.between(otpRecord.getLastSentAt(), now).getSeconds());
            if (elapsedSeconds < otpProperties.getResendCooldownSeconds()) {
                long remainingSeconds = otpProperties.getResendCooldownSeconds() - elapsedSeconds;
                throw new TooManyRequestsException(
                        "Please wait " + remainingSeconds + " seconds before requesting a new verification OTP."
                );
            }
        }

        PriorSendState priorState = new PriorSendState(
                otpRecord.getLastSentAt(),
                otpRecord.getResendCount(),
                otpRecord.getResendWindowStart()
        );

        Instant windowStart = otpRecord.getResendWindowStart();
        Duration windowDuration = Duration.ofMinutes(otpProperties.getResendWindowMinutes());
        if (windowStart == null || !windowStart.plus(windowDuration).isAfter(now)) {
            otpRecord.setResendWindowStart(now);
            otpRecord.setResendCount(1);
        } else {
            if (otpRecord.getResendCount() >= otpProperties.getMaxResendsPerWindow()) {
                throw new TooManyRequestsException(
                        "Maximum OTP resend limit reached (" + otpProperties.getMaxResendsPerWindow()
                                + " resends per " + otpProperties.getResendWindowMinutes()
                                + " minutes). Please try again later."
                );
            }
            otpRecord.setResendCount(otpRecord.getResendCount() + 1);
        }

        String rawOtp = generateOtp();
        String saltHex = generateSaltHex();
        String otpHash = computeKeyedHash(user, saltHex, rawOtp);
        Instant expiresAt = now.plus(Duration.ofMinutes(otpProperties.getExpiryMinutes()));

        otpRecord.setOtpHash(otpHash);
        otpRecord.setOtpSalt(saltHex);
        otpRecord.setExpiresAt(expiresAt);
        otpRecord.setAttemptCount(0);
        otpRecord.setLastSentAt(now);
        otpRecord.setVerifiedAt(null);
        otpRepository.save(otpRecord);

        return new IssuedOtpResult(true, user, rawOtp, expiresAt, now, priorState);
    }

    @Transactional
    public void clearFailedDeliverySendState(Long userId, Instant failedSendTimestamp, PriorSendState priorState) {
        otpRepository.findByUserIdForUpdate(userId).ifPresent(otpRecord -> {
            if (!failedSendTimestamp.equals(otpRecord.getLastSentAt())) {
                return;
            }
            otpRecord.setOtpHash(null);
            otpRecord.setOtpSalt(null);
            otpRecord.setExpiresAt(null);
            if (priorState == null) {
                otpRecord.setLastSentAt(null);
                otpRecord.setResendCount(0);
                otpRecord.setResendWindowStart(null);
            } else {
                otpRecord.setLastSentAt(priorState.lastSentAt());
                otpRecord.setResendCount(priorState.resendCount());
                otpRecord.setResendWindowStart(priorState.resendWindowStart());
            }
            otpRepository.save(otpRecord);
        });
    }

    @Transactional(noRollbackFor = {BadRequestException.class, TooManyRequestsException.class})
    public EmailVerificationResponse verifyOtp(String rawEmail, String rawOtp) {
        String normalizedEmail = EmailNormalizer.normalize(rawEmail);
        String candidateOtp = rawOtp == null ? "" : rawOtp.trim();

        User user = userRepository.findByEmailForUpdate(normalizedEmail)
                .orElseThrow(() -> new BadRequestException(
                        "Invalid or expired verification OTP. Please check your code or request a new OTP."
                ));

        if (user.getRole() != UserRole.STUDENT || user.isEmailVerified()) {
            throw new BadRequestException(
                    "Invalid or expired verification OTP. Please check your code or request a new OTP."
            );
        }

        EmailVerificationOtp otpRecord = otpRepository.findByUserIdForUpdate(user.getId())
                .orElseThrow(() -> new BadRequestException(
                        "Invalid or expired verification OTP. Please check your code or request a new OTP."
                ));

        if (!StringUtils.hasText(otpRecord.getOtpHash())
                || !StringUtils.hasText(otpRecord.getOtpSalt())
                || otpRecord.getExpiresAt() == null) {
            if (otpRecord.getAttemptCount() >= otpProperties.getMaxAttempts()) {
                throw new TooManyRequestsException(
                        "Maximum incorrect verification attempts exceeded. Please request a new OTP."
                );
            }
            throw new BadRequestException("No active verification OTP found. Please request a new OTP.");
        }

        Instant now = clock.instant();
        if (!otpRecord.getExpiresAt().isAfter(now)) {
            invalidateOtpSecret(otpRecord);
            otpRepository.save(otpRecord);
            throw new BadRequestException("Verification OTP has expired. Please request a new OTP.");
        }

        if (otpRecord.getAttemptCount() >= otpProperties.getMaxAttempts()) {
            invalidateOtpSecret(otpRecord);
            otpRepository.save(otpRecord);
            throw new TooManyRequestsException(
                    "Maximum incorrect verification attempts exceeded. Please request a new OTP."
            );
        }

        String computedHash = computeKeyedHash(user, otpRecord.getOtpSalt(), candidateOtp);
        boolean matches = constantTimeEquals(otpRecord.getOtpHash(), computedHash);
        if (!matches) {
            int nextAttempts = otpRecord.getAttemptCount() + 1;
            otpRecord.setAttemptCount(nextAttempts);
            if (nextAttempts >= otpProperties.getMaxAttempts()) {
                invalidateOtpSecret(otpRecord);
                otpRepository.save(otpRecord);
                throw new TooManyRequestsException(
                        "Invalid verification OTP. Maximum attempts exceeded; please request a new OTP."
                );
            }
            otpRepository.save(otpRecord);
            int remaining = otpProperties.getMaxAttempts() - nextAttempts;
            throw new BadRequestException(
                    "Invalid verification OTP. " + remaining + " attempt(s) remaining."
            );
        }

        user.setEmailVerified(true);
        user.setEmailVerifiedAt(LocalDateTime.ofInstant(now, clock.getZone()));
        userRepository.save(user);

        invalidateOtpSecret(otpRecord);
        otpRecord.setAttemptCount(0);
        otpRecord.setVerifiedAt(now);
        otpRepository.save(otpRecord);

        return EmailVerificationResponse.builder()
                .verified(true)
                .email(user.getEmail())
                .institution(user.getInstitution())
                .branch(user.getBranch())
                .build();
    }

    String generateOtp() {
        int upperBound = 1;
        for (int i = 0; i < otpProperties.getLength(); i++) {
            upperBound *= 10;
        }
        int code = secureRandom.nextInt(upperBound);
        return String.format(Locale.ROOT, "%0" + otpProperties.getLength() + "d", code);
    }

    String computeKeyedHash(User user, String saltHex, String rawOtp) {
        String secret = OtpConfigurationValidator.resolveEffectiveHashSecret(
                otpProperties.getHashSecret(),
                jwtProperties != null ? jwtProperties.getSecret() : null
        );
        if (!StringUtils.hasText(secret)) {
            throw new IllegalStateException("OTP hash secret must be configured");
        }
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            SecretKeySpec keySpec = new SecretKeySpec(secret.trim().getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM);
            mac.init(keySpec);
            String payload = user.getId() + ":" + EmailNormalizer.normalize(user.getEmail()) + ":" + saltHex + ":" + rawOtp;
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to compute OTP verification hash", ex);
        }
    }

    static boolean constantTimeEquals(String expectedHex, String actualHex) {
        if (expectedHex == null || actualHex == null) {
            return false;
        }
        return MessageDigest.isEqual(
                expectedHex.getBytes(StandardCharsets.UTF_8),
                actualHex.getBytes(StandardCharsets.UTF_8)
        );
    }

    private String generateSaltHex() {
        byte[] salt = new byte[SALT_BYTES];
        secureRandom.nextBytes(salt);
        return HexFormat.of().formatHex(salt);
    }

    private void invalidateOtpSecret(EmailVerificationOtp otpRecord) {
        otpRecord.setOtpHash(null);
        otpRecord.setOtpSalt(null);
        otpRecord.setExpiresAt(null);
    }

    public record PriorSendState(Instant lastSentAt, int resendCount, Instant resendWindowStart) {
    }

    public record IssuedOtpResult(
            boolean eligible,
            User user,
            String rawOtp,
            Instant expiresAt,
            Instant sentAt,
            PriorSendState priorState
    ) {
        static IssuedOtpResult ineligible() {
            return new IssuedOtpResult(false, null, null, null, null, null);
        }
    }
}
