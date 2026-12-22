package com.placement.auth.service;

import com.placement.auth.dto.EmailVerificationResponse;
import com.placement.auth.dto.ResendOtpResponse;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.EmailVerificationOtp;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.EmailVerificationOtpRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.OtpDeliveryException;
import com.placement.common.exception.TooManyRequestsException;
import com.placement.config.JwtProperties;
import com.placement.config.OtpProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OtpServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private EmailVerificationOtpRepository otpRepository;
    @Mock
    private OtpEmailService otpEmailService;

    private OtpProperties otpProperties;
    private MutableClock clock;
    private OtpPersistenceService persistenceService;
    private OtpService otpService;

    @BeforeEach
    void setUp() {
        otpProperties = new OtpProperties();
        otpProperties.setLength(6);
        otpProperties.setExpiryMinutes(5);
        otpProperties.setMaxAttempts(5);
        otpProperties.setResendCooldownSeconds(60);
        otpProperties.setMaxResendsPerWindow(5);
        otpProperties.setResendWindowMinutes(60);
        otpProperties.setHashSecret("unit-test-otp-pepper-secret-value-123456");

        clock = new MutableClock(Instant.parse("2026-12-18T10:00:00Z"));
        persistenceService = new OtpPersistenceService(userRepository, otpRepository, otpProperties, clock);
        otpService = new OtpService(persistenceService, otpEmailService, otpProperties);
    }

    @Test
    void generateOtp_producesSixNumericDigitsPreservingLeadingZeroes() {
        for (int i = 0; i < 100; i++) {
            String otp = persistenceService.generateOtp();
            assertThat(otp).matches("^\\d{6}$");
        }

        User sampleUser = pendingStudent(10L, "student.it27@jecrc.ac.in", Institution.JECRC_FOUNDATION, DepartmentBranch.IT);
        String zeroPaddedHash = persistenceService.computeKeyedHash(sampleUser, "salt123", "000421");
        String wrongHash = persistenceService.computeKeyedHash(sampleUser, "salt123", "000422");

        assertThat(OtpPersistenceService.constantTimeEquals(zeroPaddedHash, zeroPaddedHash)).isTrue();
        assertThat(OtpPersistenceService.constantTimeEquals(zeroPaddedHash, wrongHash)).isFalse();
        assertThat(zeroPaddedHash).hasSize(64).doesNotContain("000421");
    }

    @Test
    void registerPendingStudentAndSendOtp_storesSaltedHashWithoutExposingPlaintextAndHandlesSmtpFailure() {
        when(userRepository.findByEmailForUpdate("pranay.it27@jecrc.ac.in")).thenReturn(Optional.empty());
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(5L);
            return u;
        });

        AtomicReference<EmailVerificationOtp> storedOtp = new AtomicReference<>();
        when(otpRepository.save(any(EmailVerificationOtp.class))).thenAnswer(inv -> {
            EmailVerificationOtp rec = inv.getArgument(0);
            storedOtp.set(rec);
            return rec;
        });

        ArgumentCaptor<String> sentOtpCaptor = ArgumentCaptor.forClass(String.class);
        OtpService.PendingRegistrationOutcome outcome = otpService.registerPendingStudentAndSendOtp(
                "Pranay Gupta",
                "pranay.it27@jecrc.ac.in",
                "$2a$10$encoded",
                Institution.JECRC_FOUNDATION,
                DepartmentBranch.IT
        );

        verify(otpEmailService).sendVerificationOtp(any(User.class), sentOtpCaptor.capture());
        String rawOtp = sentOtpCaptor.getValue();

        assertThat(rawOtp).matches("^\\d{6}$");
        assertThat(outcome.user().isEmailVerified()).isFalse();
        assertThat(outcome.user().getInstitution()).isEqualTo(Institution.JECRC_FOUNDATION);
        assertThat(outcome.user().getBranch()).isEqualTo(DepartmentBranch.IT);
        assertThat(storedOtp.get().getOtpHash()).isNotEqualTo(rawOtp);
        assertThat(storedOtp.get().getOtpSalt()).hasSize(32);
        assertThat(storedOtp.get().getExpiresAt()).isEqualTo(clock.instant().plusSeconds(300));

        // Now verify SMTP failure clears cooldown & otp hash without rolling back pending user creation
        doThrow(new OtpDeliveryException("SMTP down")).when(otpEmailService).sendVerificationOtp(any(), anyString());
        when(otpRepository.findByUserIdForUpdate(5L)).thenReturn(Optional.of(storedOtp.get()));

        assertThatThrownBy(() -> otpService.registerPendingStudentAndSendOtp(
                "Pranay Gupta",
                "pranay.it27@jecrc.ac.in",
                "$2a$10$encoded",
                Institution.JECRC_FOUNDATION,
                DepartmentBranch.IT
        )).isInstanceOf(OtpDeliveryException.class);

        assertThat(storedOtp.get().getOtpHash()).isNull();
        assertThat(storedOtp.get().getLastSentAt()).isNull();
    }

    @Test
    void registerPendingStudentAndSendOtp_handlesConstraintViolationWithoutPersistingOtpOrSendingMail() {
        when(userRepository.findByEmailForUpdate("race.it27@jecrc.ac.in")).thenReturn(Optional.empty());
        when(userRepository.saveAndFlush(any(User.class)))
                .thenThrow(new DataIntegrityViolationException("uk_users_email"));

        OtpService.PendingRegistrationOutcome outcome = otpService.registerPendingStudentAndSendOtp(
                "Race Student",
                "race.it27@jecrc.ac.in",
                "$2a$10$encoded",
                Institution.JECRC_FOUNDATION,
                DepartmentBranch.IT
        );

        assertThat(outcome.user()).isNull();
        assertThat(outcome.expiresAt()).isNotNull();
        verifyNoInteractions(otpRepository, otpEmailService);
    }

    @Test
    void verifyOtp_succeedsWithinExpiryClearsHashAndPreventsReuse() {
        User student = pendingStudent(11L, "ananya.ece27@jecrc.ac.in", Institution.JECRC_FOUNDATION, DepartmentBranch.ECE);
        EmailVerificationOtp otpRecord = createOtpRecord(student, "004219");

        when(userRepository.findByEmailForUpdate("ananya.ece27@jecrc.ac.in")).thenReturn(Optional.of(student));
        when(otpRepository.findByUserIdForUpdate(11L)).thenReturn(Optional.of(otpRecord));

        // 4m59s -> still valid
        clock.advanceSeconds(299);
        EmailVerificationResponse response = otpService.verifyEmailOtp("ananya.ece27@jecrc.ac.in", "004219");

        assertThat(response.isVerified()).isTrue();
        assertThat(response.getInstitution()).isEqualTo(Institution.JECRC_FOUNDATION);
        assertThat(response.getBranch()).isEqualTo(DepartmentBranch.ECE);
        assertThat(student.isEmailVerified()).isTrue();
        assertThat(student.getEmailVerifiedAt()).isNotNull();
        assertThat(otpRecord.getOtpHash()).isNull();
        assertThat(otpRecord.getOtpSalt()).isNull();
        assertThat(otpRecord.getExpiresAt()).isNull();
        assertThat(otpRecord.getVerifiedAt()).isEqualTo(clock.instant());

        // Attempting reuse fails with normalized message (no account-verified enumeration)
        assertThatThrownBy(() -> otpService.verifyEmailOtp("ananya.ece27@jecrc.ac.in", "004219"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Invalid or expired verification OTP. Please check your code or request a new OTP.");
    }

    @Test
    void verifyOtp_returnsUniformMessageForUnknownNonStudentVerifiedAndMissingOtpStates() {
        String expectedMessage = "Invalid or expired verification OTP. Please check your code or request a new OTP.";

        // 1. Unknown email
        when(userRepository.findByEmailForUpdate("unknown.it27@jecrc.ac.in")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> otpService.verifyEmailOtp("unknown.it27@jecrc.ac.in", "123456"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage(expectedMessage);

        // 2. Non-student account
        User companyUser = new User();
        companyUser.setId(50L);
        companyUser.setEmail("hr@acme.com");
        companyUser.setRole(UserRole.COMPANY);
        companyUser.setEmailVerified(true);
        when(userRepository.findByEmailForUpdate("hr@acme.com")).thenReturn(Optional.of(companyUser));
        assertThatThrownBy(() -> otpService.verifyEmailOtp("hr@acme.com", "123456"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage(expectedMessage);

        // 3. Verified student
        User verifiedStudent = pendingStudent(51L, "verified.it27@jecrc.ac.in", Institution.JECRC_FOUNDATION, DepartmentBranch.IT);
        verifiedStudent.setEmailVerified(true);
        when(userRepository.findByEmailForUpdate("verified.it27@jecrc.ac.in")).thenReturn(Optional.of(verifiedStudent));
        assertThatThrownBy(() -> otpService.verifyEmailOtp("verified.it27@jecrc.ac.in", "123456"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage(expectedMessage);

        // 4. Pending student with missing OTP record
        User pendingNoOtp = pendingStudent(52L, "pending.it27@jecrc.ac.in", Institution.JECRC_FOUNDATION, DepartmentBranch.IT);
        when(userRepository.findByEmailForUpdate("pending.it27@jecrc.ac.in")).thenReturn(Optional.of(pendingNoOtp));
        when(otpRepository.findByUserIdForUpdate(52L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> otpService.verifyEmailOtp("pending.it27@jecrc.ac.in", "123456"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage(expectedMessage);
    }

    @Test
    void verifyOtp_rejectsExpiredOtpAtExactFiveMinuteMark() {
        User student = pendingStudent(12L, "student.cse27@jecrc.ac.in", Institution.JECRC_FOUNDATION, DepartmentBranch.CSE);
        EmailVerificationOtp otpRecord = createOtpRecord(student, "654321");

        when(userRepository.findByEmailForUpdate("student.cse27@jecrc.ac.in")).thenReturn(Optional.of(student));
        when(otpRepository.findByUserIdForUpdate(12L)).thenReturn(Optional.of(otpRecord));

        clock.advanceSeconds(300); // exact expiry boundary

        assertThatThrownBy(() -> otpService.verifyEmailOtp("student.cse27@jecrc.ac.in", "654321"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("expired");

        assertThat(student.isEmailVerified()).isFalse();
        assertThat(otpRecord.getOtpHash()).isNull();
    }

    @Test
    void verifyOtp_tracksIncorrectAttemptsAndLocksOnFifthFailure() {
        User student = pendingStudent(13L, "rohan.it27@jecrc.ac.in", Institution.JECRC_FOUNDATION, DepartmentBranch.IT);
        EmailVerificationOtp otpRecord = createOtpRecord(student, "123456");

        when(userRepository.findByEmailForUpdate("rohan.it27@jecrc.ac.in")).thenReturn(Optional.of(student));
        when(otpRepository.findByUserIdForUpdate(13L)).thenReturn(Optional.of(otpRecord));

        for (int attempt = 1; attempt <= 4; attempt++) {
            int expectedRemaining = 5 - attempt;
            assertThatThrownBy(() -> otpService.verifyEmailOtp("rohan.it27@jecrc.ac.in", "999999"))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining(expectedRemaining + " attempt(s) remaining");
            assertThat(otpRecord.getAttemptCount()).isEqualTo(attempt);
        }

        assertThatThrownBy(() -> otpService.verifyEmailOtp("rohan.it27@jecrc.ac.in", "999999"))
                .isInstanceOf(TooManyRequestsException.class)
                .hasMessageContaining("Maximum attempts");
        assertThat(otpRecord.getOtpHash()).isNull();

        // Even the formerly valid OTP is now invalidated after lockout
        assertThatThrownBy(() -> otpService.verifyEmailOtp("rohan.it27@jecrc.ac.in", "123456"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void resendOtp_enforcesCooldownWindowLimitsResetsAttemptsAndIgnoresIneligibleAccounts() {
        User student = pendingStudent(14L, "meera.ee27@jecrc.ac.in", Institution.JECRC_FOUNDATION, DepartmentBranch.EE);
        EmailVerificationOtp otpRecord = createOtpRecord(student, "111222");
        otpRecord.setAttemptCount(3);
        String oldHash = otpRecord.getOtpHash();

        when(userRepository.findByEmailForUpdate("meera.ee27@jecrc.ac.in")).thenReturn(Optional.of(student));
        when(otpRepository.findByUserIdForUpdate(14L)).thenReturn(Optional.of(otpRecord));

        // Cooldown rejection at +59s
        clock.advanceSeconds(59);
        assertThatThrownBy(() -> otpService.resendOtp("meera.ee27@jecrc.ac.in"))
                .isInstanceOf(TooManyRequestsException.class)
                .hasMessageContaining("Please wait 1 seconds");
        verifyNoInteractions(otpEmailService);

        // Allowed at +60s -> resets attemptCount, replaces OTP hash, increments resendCount
        for (int i = 1; i <= 5; i++) {
            clock.advanceSeconds(60);
            ResendOtpResponse res = otpService.resendOtp("meera.ee27@jecrc.ac.in");
            assertThat(res.isSent()).isTrue();
            assertThat(otpRecord.getAttemptCount()).isZero();
            assertThat(otpRecord.getResendCount()).isEqualTo(i);
            assertThat(otpRecord.getOtpHash()).isNotEqualTo(oldHash);
            oldHash = otpRecord.getOtpHash();
        }

        // 6th resend within 60-minute window blocked
        clock.advanceSeconds(60);
        assertThatThrownBy(() -> otpService.resendOtp("meera.ee27@jecrc.ac.in"))
                .isInstanceOf(TooManyRequestsException.class)
                .hasMessageContaining("Maximum OTP resend limit reached");

        // After 60 minutes from window start -> allowed again
        clock.advanceSeconds(3600);
        ResendOtpResponse postWindow = otpService.resendOtp("meera.ee27@jecrc.ac.in");
        assertThat(postWindow.isSent()).isTrue();
        assertThat(otpRecord.getResendCount()).isEqualTo(1);

        // Ineligible accounts (COMPANY, verified STUDENT, unknown) return safe response with 0 emails sent
        reset(otpEmailService);
        User companyUser = new User();
        companyUser.setId(99L);
        companyUser.setEmail("hr@acme.com");
        companyUser.setRole(UserRole.COMPANY);
        companyUser.setEmailVerified(true);

        when(userRepository.findByEmailForUpdate("hr@acme.com")).thenReturn(Optional.of(companyUser));
        when(userRepository.findByEmailForUpdate("missing@jecrc.ac.in")).thenReturn(Optional.empty());

        ResendOtpResponse companyRes = otpService.resendOtp("hr@acme.com");
        ResendOtpResponse unknownRes = otpService.resendOtp("missing@jecrc.ac.in");
        assertThat(companyRes.isSent()).isTrue();
        assertThat(companyRes.getExpiresAt()).isNull();
        assertThat(unknownRes.isSent()).isTrue();
        verifyNoInteractions(otpEmailService);
    }

    @Test
    void createPendingStudent_returnsGenericNonDisclosingOutcomeForDuplicateUnverifiedStudent() {
        User unverified = pendingStudent(20L, "pending.cse27@jecrc.ac.in", Institution.JECRC_FOUNDATION, DepartmentBranch.CSE);
        when(userRepository.findByEmailForUpdate("pending.cse27@jecrc.ac.in")).thenReturn(Optional.of(unverified));

        OtpService.PendingRegistrationOutcome outcome = otpService.registerPendingStudentAndSendOtp(
                "Changed Name",
                "pending.cse27@jecrc.ac.in",
                "newPasswordHash",
                Institution.JECRC_FOUNDATION,
                DepartmentBranch.CSE
        );

        assertThat(outcome.user()).isNull();
        assertThat(outcome.expiresAt()).isNotNull();
        assertThat(unverified.getPassword()).isEqualTo("$2a$10$original");
        verifyNoInteractions(otpEmailService);
    }

    @Test
    void computeKeyedHash_fallsBackToJwtSecretWhenOtpSecretIsBlank_andFailsWhenBothMissing() {
        User student = pendingStudent(21L, "fallback.it27@jecrc.ac.in", Institution.JECRC_FOUNDATION, DepartmentBranch.IT);
        JwtProperties jwtProps = new JwtProperties();
        jwtProps.setSecret("jwt-fallback-secret-for-otp-hash-test-256-bits");

        for (String blankOrMissing : new String[]{null, "", "   \t  "}) {
            OtpProperties blankOtp = new OtpProperties();
            blankOtp.setHashSecret(blankOrMissing);
            OtpPersistenceService fallbackService = new OtpPersistenceService(
                    userRepository, otpRepository, blankOtp, jwtProps, clock
            );
            assertThat(fallbackService.computeKeyedHash(student, "salt1234", "654321")).hasSize(64);
        }

        OtpProperties noSecretOtp = new OtpProperties();
        noSecretOtp.setHashSecret("  ");
        JwtProperties emptyJwt = new JwtProperties();
        emptyJwt.setSecret("  ");
        OtpPersistenceService unconfigured = new OtpPersistenceService(
                userRepository, otpRepository, noSecretOtp, emptyJwt, clock
        );
        assertThatThrownBy(() -> unconfigured.computeKeyedHash(student, "salt1234", "654321"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("OTP hash secret must be configured");
    }

    private User pendingStudent(Long id, String email, Institution institution, DepartmentBranch branch) {
        User u = new User();
        u.setId(id);
        u.setFullName("Student User");
        u.setEmail(email);
        u.setPassword("$2a$10$original");
        u.setRole(UserRole.STUDENT);
        u.setInstitution(institution);
        u.setBranch(branch);
        u.setEnabled(true);
        u.setEmailVerified(false);
        return u;
    }

    private EmailVerificationOtp createOtpRecord(User user, String rawOtp) {
        String salt = "abcdef0123456789abcdef0123456789";
        EmailVerificationOtp otpRecord = new EmailVerificationOtp();
        otpRecord.setId(1L);
        otpRecord.setUser(user);
        otpRecord.setOtpSalt(salt);
        otpRecord.setOtpHash(persistenceService.computeKeyedHash(user, salt, rawOtp));
        otpRecord.setExpiresAt(clock.instant().plusSeconds(300));
        otpRecord.setLastSentAt(clock.instant());
        otpRecord.setResendWindowStart(clock.instant());
        otpRecord.setResendCount(0);
        otpRecord.setAttemptCount(0);
        return otpRecord;
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        void advanceSeconds(long seconds) {
            this.current = this.current.plusSeconds(seconds);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
