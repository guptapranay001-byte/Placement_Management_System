package com.placement.auth.service;

import com.placement.auth.dto.AuthResponse;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.config.InstitutionalEmailProperties;
import com.placement.config.OtpProperties;
import com.placement.security.JwtService;
import com.placement.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private JwtService jwtService;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private OtpService otpService;
    @Spy
    private OtpProperties otpProperties = defaultRequiredOtpProperties();
    @Spy
    private InstitutionalEmailProperties institutionalEmailProperties = new InstitutionalEmailProperties();
    @Spy
    private Clock clock = Clock.fixed(Instant.parse("2026-12-18T12:00:00Z"), ZoneOffset.UTC);

    private RegistrationPersistenceService registrationPersistenceService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        registrationPersistenceService = new RegistrationPersistenceService(
                userRepository,
                jwtService,
                refreshTokenService,
                clock
        );
        authService = new AuthService(
                userRepository,
                passwordEncoder,
                authenticationManager,
                jwtService,
                refreshTokenService,
                otpService,
                registrationPersistenceService,
                otpProperties,
                institutionalEmailProperties
        );
    }

    private static OtpProperties defaultRequiredOtpProperties() {
        OtpProperties props = new OtpProperties();
        props.setVerificationRequired(true);
        return props;
    }

    @Test
    void register_rejectsAdminSelfRegistration() {
        for (UserRole adminRole : new UserRole[]{UserRole.SUPER_ADMIN, UserRole.BRANCH_ADMIN}) {
            RegisterRequest request = new RegisterRequest();
            request.setFullName("Admin User");
            request.setEmail("admin@college.edu");
            request.setPassword("StrongPass@123");
            request.setRole(adminRole);

            assertThatThrownBy(() -> authService.register(request))
                    .isInstanceOf(ForbiddenOperationException.class);
        }

        verifyNoInteractions(userRepository);
    }

    @Test
    void register_rejectsDuplicateEmail() {
        RegisterRequest request = new RegisterRequest();
        request.setFullName("Priya Patel");
        request.setEmail("Priya.Csai27@JECRC.AC.IN");
        request.setPassword("StrongPass@123");
        request.setRole(UserRole.STUDENT);

        when(passwordEncoder.encode("StrongPass@123")).thenReturn("$2a$10$encoded");
        when(otpService.registerPendingStudentAndSendOtp(
                eq("Priya Patel"),
                eq("priya.csai27@jecrc.ac.in"),
                eq("$2a$10$encoded"),
                eq(Institution.JECRC_FOUNDATION),
                eq(DepartmentBranch.CSAI)
        )).thenReturn(new OtpService.PendingRegistrationOutcome(null, java.time.Instant.now().plusSeconds(300)));

        AuthResponse response = authService.register(request);
        assertThat(response.isVerificationRequired()).isTrue();
        assertThat(response.getUser()).isNull();
        assertThat(response.getAccessToken()).isNull();
        assertThat(response.getRefreshToken()).isNull();
        verifyNoInteractions(jwtService, refreshTokenService);
    }

    @Test
    void register_createsPendingStudentWithoutIssuingTokens() {
        RegisterRequest request = new RegisterRequest();
        request.setFullName("  Priya Patel  ");
        request.setEmail("  Priya.Csai27@JECRC.AC.IN ");
        request.setPassword("StrongPass@123");
        request.setRole(UserRole.STUDENT);

        User pendingStudent = new User();
        pendingStudent.setId(7L);
        pendingStudent.setFullName("Priya Patel");
        pendingStudent.setEmail("priya.csai27@jecrc.ac.in");
        pendingStudent.setPassword("$2a$10$encoded");
        pendingStudent.setRole(UserRole.STUDENT);
        pendingStudent.setInstitution(Institution.JECRC_FOUNDATION);
        pendingStudent.setBranch(DepartmentBranch.CSAI);
        pendingStudent.setEnabled(true);
        pendingStudent.setEmailVerified(false);
        Instant expiresAt = Instant.parse("2026-12-18T12:05:00Z");

        when(passwordEncoder.encode("StrongPass@123")).thenReturn("$2a$10$encoded");
        when(otpService.registerPendingStudentAndSendOtp(
                "  Priya Patel  ",
                "priya.csai27@jecrc.ac.in",
                "$2a$10$encoded",
                Institution.JECRC_FOUNDATION,
                DepartmentBranch.CSAI
        )).thenReturn(new OtpService.PendingRegistrationOutcome(pendingStudent, expiresAt));

        AuthResponse response = authService.register(request);

        assertThat(response.isVerificationRequired()).isTrue();
        assertThat(response.getVerificationExpiresAt()).isEqualTo(expiresAt);
        assertThat(response.getAccessToken()).isNull();
        assertThat(response.getRefreshToken()).isNull();
        assertThat(response.getUser().getEmail()).isEqualTo("priya.csai27@jecrc.ac.in");
        assertThat(response.getUser().getInstitution()).isEqualTo(Institution.JECRC_FOUNDATION);
        assertThat(response.getUser().getBranch()).isEqualTo(DepartmentBranch.CSAI);
        assertThat(response.getUser().isEmailVerified()).isFalse();
        verifyNoInteractions(jwtService, refreshTokenService);
    }

    @Test
    void registerCompany_keepsImmediateTokenIssuanceUnchanged() {
        RegisterRequest request = new RegisterRequest();
        request.setFullName("  Acme HR  ");
        request.setEmail("  HR@Acme.Com ");
        request.setPassword("StrongPass@123");
        request.setRole(UserRole.COMPANY);

        when(userRepository.findByEmailForUpdate("hr@acme.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("StrongPass@123")).thenReturn("$2a$10$encoded");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(8L);
            return u;
        });
        when(jwtService.generateAccessToken(any(UserPrincipal.class))).thenReturn("company-jwt");
        when(jwtService.getAccessTokenExpirationMs()).thenReturn(900_000L);
        when(refreshTokenService.issueToken(any(User.class))).thenReturn("company-refresh");

        AuthResponse response = authService.register(request);

        ArgumentCaptor<User> savedCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(savedCaptor.capture());

        assertThat(savedCaptor.getValue().isEmailVerified()).isTrue();
        assertThat(savedCaptor.getValue().getInstitution()).isNull();
        assertThat(response.isVerificationRequired()).isFalse();
        assertThat(response.getAccessToken()).isEqualTo("company-jwt");
        assertThat(response.getRefreshToken()).isEqualTo("company-refresh");
        verifyNoInteractions(otpService);
    }

    @Test
    void registerCompany_translatesConstraintViolationIntoDuplicateResourceExceptionWithoutIssuingTokens() {
        RegisterRequest request = new RegisterRequest();
        request.setFullName("Acme HR");
        request.setEmail("hr@acme.com");
        request.setPassword("StrongPass@123");
        request.setRole(UserRole.COMPANY);

        when(passwordEncoder.encode("StrongPass@123")).thenReturn("$2a$10$encoded");
        when(userRepository.findByEmailForUpdate("hr@acme.com")).thenReturn(Optional.empty());
        when(userRepository.saveAndFlush(any(User.class)))
                .thenThrow(new DataIntegrityViolationException("uk_users_email"));

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Unable to complete registration with the provided details.");

        verifyNoInteractions(jwtService, refreshTokenService, otpService);
    }

    @Test
    void login_rejectsWrongPasswordBeforeCheckingVerification() {
        LoginRequest badPasswordReq = new LoginRequest();
        badPasswordReq.setEmail("unverified.it27@jecrc.ac.in");
        badPasswordReq.setPassword("WrongPass");
        badPasswordReq.setExpectedRole(UserRole.STUDENT);

        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> authService.login(badPasswordReq))
                .isInstanceOf(BadCredentialsException.class);
        verifyNoInteractions(jwtService, refreshTokenService);
    }

    @Test
    void login_rejectsUnverifiedStudentAfterPasswordCheckWithoutIssuingTokens() {
        User unverified = buildUser(31L, "unverified.it27@jecrc.ac.in", UserRole.STUDENT);
        unverified.setEmailVerified(false);
        UserPrincipal principal = UserPrincipal.from(unverified);
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());

        LoginRequest validPasswordReq = new LoginRequest();
        validPasswordReq.setEmail("unverified.it27@jecrc.ac.in");
        validPasswordReq.setPassword("Secret@123");
        validPasswordReq.setExpectedRole(UserRole.STUDENT);

        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(userRepository.findById(31L)).thenReturn(Optional.of(unverified));

        assertThatThrownBy(() -> authService.login(validPasswordReq))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("Email verification required");
        verifyNoInteractions(jwtService, refreshTokenService);
    }

    @Test
    void registerStudent_whenOtpDisabled_savesVerifiedStudentWithInstitutionAndIssuesTokensWithoutOtp() {
        otpProperties.setVerificationRequired(false);

        RegisterRequest request = new RegisterRequest();
        request.setFullName("  Pranay Gupta ");
        request.setEmail("pranay.gupta.it27@jecrc.ac.in");
        request.setPassword("StrongPass@123");
        request.setRole(UserRole.STUDENT);

        when(userRepository.findByEmailForUpdate("pranay.gupta.it27@jecrc.ac.in")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("StrongPass@123")).thenReturn("$2a$10$encoded");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(55L);
            return u;
        });
        when(jwtService.generateAccessToken(any(UserPrincipal.class))).thenReturn("student-jwt");
        when(jwtService.getAccessTokenExpirationMs()).thenReturn(900_000L);
        when(refreshTokenService.issueToken(any(User.class))).thenReturn("student-refresh");

        AuthResponse response = authService.register(request);

        ArgumentCaptor<User> savedCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(savedCaptor.capture());

        User saved = savedCaptor.getValue();
        assertThat(saved.isEmailVerified()).isTrue();
        assertThat(saved.getEmailVerifiedAt()).isNotNull();
        assertThat(saved.getInstitution()).isEqualTo(Institution.JECRC_FOUNDATION);
        assertThat(saved.getBranch()).isEqualTo(DepartmentBranch.IT);
        assertThat(response.getUser().getBranch()).isEqualTo(DepartmentBranch.IT);
        assertThat(response.isVerificationRequired()).isFalse();
        assertThat(response.getAccessToken()).isEqualTo("student-jwt");
        assertThat(response.getRefreshToken()).isEqualTo("student-refresh");
        verifyNoInteractions(otpService);
    }

    @Test
    void registerStudent_whenOtpDisabled_translatesConstraintViolationIntoDuplicateResourceException() {
        otpProperties.setVerificationRequired(false);

        RegisterRequest request = new RegisterRequest();
        request.setFullName("Pranay Gupta");
        request.setEmail("pranay.gupta.it27@jecrc.ac.in");
        request.setPassword("StrongPass@123");
        request.setRole(UserRole.STUDENT);

        when(passwordEncoder.encode("StrongPass@123")).thenReturn("$2a$10$encoded");
        when(userRepository.findByEmailForUpdate("pranay.gupta.it27@jecrc.ac.in")).thenReturn(Optional.empty());
        when(userRepository.saveAndFlush(any(User.class)))
                .thenThrow(new DataIntegrityViolationException("uk_users_email"));

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Unable to complete registration with the provided details.");

        verifyNoInteractions(jwtService, refreshTokenService, otpService);
    }

    @Test
    void registerStudent_rejectsJecrcUniversityWhenUniversityFlagDisabled() {
        RegisterRequest request = new RegisterRequest();
        request.setFullName("Ananya Jain");
        request.setEmail("ananya@jecrcu.edu.in");
        request.setPassword("StrongPass@123");
        request.setRole(UserRole.STUDENT);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("currently disabled");

        verifyNoInteractions(userRepository, otpService);
    }

    @Test
    void login_whenOtpDisabled_allowsStudentWithUnverifiedFlag() {
        otpProperties.setVerificationRequired(false);
        User unverified = buildUser(32L, "legacy.it27@jecrc.ac.in", UserRole.STUDENT);
        unverified.setEmailVerified(false);
        UserPrincipal principal = UserPrincipal.from(unverified);
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());

        LoginRequest loginReq = new LoginRequest();
        loginReq.setEmail("legacy.it27@jecrc.ac.in");
        loginReq.setPassword("Secret@123");
        loginReq.setExpectedRole(UserRole.STUDENT);

        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(userRepository.findById(32L)).thenReturn(Optional.of(unverified));
        when(jwtService.generateAccessToken(any(UserPrincipal.class))).thenReturn("jwt-ok");
        when(jwtService.getAccessTokenExpirationMs()).thenReturn(900_000L);
        when(refreshTokenService.issueToken(unverified)).thenReturn("refresh-ok");

        AuthResponse response = authService.login(loginReq);
        assertThat(response.getAccessToken()).isEqualTo("jwt-ok");
    }

    @Test
    void login_authenticatesNormalizedEmailAndIssuesTokens() {
        User user = new User();
        user.setId(9L);
        user.setFullName("Acme HR");
        user.setEmail("hr@acme.com");
        user.setPassword("$2a$10$encoded");
        user.setRole(UserRole.COMPANY);
        user.setEnabled(true);

        UserPrincipal principal = UserPrincipal.from(user);
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());

        LoginRequest request = new LoginRequest();
        request.setEmail("  HR@Acme.com ");
        request.setPassword("Secret@123");

        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(userRepository.findById(9L)).thenReturn(Optional.of(user));
        when(jwtService.generateAccessToken(any(UserPrincipal.class))).thenReturn("access-jwt");
        when(jwtService.getAccessTokenExpirationMs()).thenReturn(900_000L);
        when(refreshTokenService.issueToken(user)).thenReturn("opaque-refresh");

        AuthResponse response = authService.login(request);

        assertThat(response.getAccessToken()).isEqualTo("access-jwt");
        assertThat(response.getRefreshToken()).isEqualTo("opaque-refresh");
        assertThat(response.getUser().getEmail()).isEqualTo("hr@acme.com");
    }

    @Test
    void login_succeedsWhenExpectedRoleMatchesUserRole() {
        for (UserRole role : UserRole.values()) {
            reset(authenticationManager, userRepository, jwtService, refreshTokenService);

            User user = buildUser(10L + role.ordinal(), role.name().toLowerCase() + "@college.edu", role);
            UserPrincipal principal = UserPrincipal.from(user);
            UsernamePasswordAuthenticationToken auth =
                    new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());

            LoginRequest request = new LoginRequest();
            request.setEmail(user.getEmail());
            request.setPassword("Secret@123");
            request.setExpectedRole(role);

            when(authenticationManager.authenticate(any())).thenReturn(auth);
            when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
            when(jwtService.generateAccessToken(any(UserPrincipal.class))).thenReturn("access-" + role.name());
            when(jwtService.getAccessTokenExpirationMs()).thenReturn(900_000L);
            when(refreshTokenService.issueToken(user)).thenReturn("refresh-" + role.name());

            AuthResponse response = authService.login(request);

            assertThat(response.getUser().getRole()).isEqualTo(role);
            assertThat(response.getAccessToken()).isEqualTo("access-" + role.name());
            verify(refreshTokenService).issueToken(user);
        }
    }

    @Test
    void login_rejectsStudentOnAdminPortalWithoutIssuingTokens() {
        assertMismatchedRoleRejected(UserRole.STUDENT, UserRole.SUPER_ADMIN);
    }

    @Test
    void login_rejectsCompanyOnStudentPortalWithoutIssuingTokens() {
        assertMismatchedRoleRejected(UserRole.COMPANY, UserRole.STUDENT);
    }

    @Test
    void login_rejectsAdminOnCompanyPortalWithoutIssuingTokens() {
        assertMismatchedRoleRejected(UserRole.SUPER_ADMIN, UserRole.COMPANY);
    }

    @Test
    void login_adminPortalAcceptsSuperAndBranchAdminAndRejectsNonAdmins() {
        User branchAdmin = buildUser(41L, "it.admin@jecrc.ac.in", UserRole.BRANCH_ADMIN);
        branchAdmin.setBranch(DepartmentBranch.IT);
        UserPrincipal branchPrincipal = UserPrincipal.from(branchAdmin);
        UsernamePasswordAuthenticationToken branchAuth =
                new UsernamePasswordAuthenticationToken(branchPrincipal, null, branchPrincipal.getAuthorities());

        LoginRequest adminPortalReq = new LoginRequest();
        adminPortalReq.setEmail("it.admin@jecrc.ac.in");
        adminPortalReq.setPassword("Secret@123");
        adminPortalReq.setExpectedPortal(com.placement.auth.dto.LoginPortal.ADMIN);

        when(authenticationManager.authenticate(any())).thenReturn(branchAuth);
        when(userRepository.findById(41L)).thenReturn(Optional.of(branchAdmin));
        when(jwtService.generateAccessToken(any(UserPrincipal.class))).thenReturn("branch-admin-jwt");
        when(jwtService.getAccessTokenExpirationMs()).thenReturn(900_000L);
        when(refreshTokenService.issueToken(branchAdmin)).thenReturn("branch-admin-refresh");

        AuthResponse branchResponse = authService.login(adminPortalReq);
        assertThat(branchResponse.getUser().getRole()).isEqualTo(UserRole.BRANCH_ADMIN);
        assertThat(branchResponse.getUser().getBranch()).isEqualTo(DepartmentBranch.IT);

        User student = buildUser(42L, "student.it27@jecrc.ac.in", UserRole.STUDENT);
        UserPrincipal studentPrincipal = UserPrincipal.from(student);
        UsernamePasswordAuthenticationToken studentAuth =
                new UsernamePasswordAuthenticationToken(studentPrincipal, null, studentPrincipal.getAuthorities());

        LoginRequest studentOnAdminPortal = new LoginRequest();
        studentOnAdminPortal.setEmail("student.it27@jecrc.ac.in");
        studentOnAdminPortal.setPassword("Secret@123");
        studentOnAdminPortal.setExpectedPortal(com.placement.auth.dto.LoginPortal.ADMIN);

        when(authenticationManager.authenticate(any())).thenReturn(studentAuth);
        when(userRepository.findById(42L)).thenReturn(Optional.of(student));

        assertThatThrownBy(() -> authService.login(studentOnAdminPortal))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("not authorized for this login portal");
    }

    @Test
    void logoutAll_revokesAllUserRefreshTokens() {
        authService.logoutAll(88L);
        verify(refreshTokenService).revokeAllUserTokens(88L);
    }

    private void assertMismatchedRoleRejected(UserRole actualRole, UserRole expectedRole) {
        User user = buildUser(25L, "user@college.edu", actualRole);
        UserPrincipal principal = UserPrincipal.from(user);
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());

        LoginRequest request = new LoginRequest();
        request.setEmail(user.getEmail());
        request.setPassword("Secret@123");
        request.setExpectedRole(expectedRole);

        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(userRepository.findById(25L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("not authorized for this login portal");

        verifyNoInteractions(jwtService, refreshTokenService);
    }

    private User buildUser(Long id, String email, UserRole role) {
        User user = new User();
        user.setId(id);
        user.setFullName("Test " + role.name());
        user.setEmail(email);
        user.setPassword("$2a$10$encoded");
        user.setRole(role);
        user.setEnabled(true);
        return user;
    }
}
