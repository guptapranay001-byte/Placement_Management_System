package com.placement.auth.service;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.security.JwtService;
import com.placement.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Executes direct (non-OTP student and company) user creation and initial token issuance
 * inside a single atomic database transaction.
 */
@Service
@RequiredArgsConstructor
public class RegistrationPersistenceService {

    static final String DUPLICATE_EMAIL_MESSAGE = "Unable to complete registration with the provided details.";

    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final Clock clock;

    @Transactional
    public DirectRegistrationOutcome registerDirectUser(
            String fullName,
            String normalizedEmail,
            String encodedPassword,
            UserRole role,
            Institution institution,
            DepartmentBranch branch
    ) {
        if (userRepository.findByEmailForUpdate(normalizedEmail).isPresent()) {
            throw new DuplicateResourceException(DUPLICATE_EMAIL_MESSAGE);
        }

        User user = new User();
        user.setFullName(fullName.trim());
        user.setEmail(normalizedEmail);
        user.setPassword(encodedPassword);
        user.setRole(role);
        user.setInstitution(role == UserRole.STUDENT ? institution : null);
        user.setBranch(role == UserRole.STUDENT ? branch : null);
        user.setEnabled(true);
        user.setEmailVerified(true);
        if (role == UserRole.STUDENT) {
            user.setEmailVerifiedAt(LocalDateTime.now(clock));
        }

        User savedUser;
        try {
            savedUser = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException(DUPLICATE_EMAIL_MESSAGE);
        }

        UserPrincipal principal = UserPrincipal.from(savedUser);
        String accessToken = jwtService.generateAccessToken(principal);
        String refreshToken = refreshTokenService.issueToken(savedUser);
        return new DirectRegistrationOutcome(savedUser, accessToken, refreshToken);
    }

    public record DirectRegistrationOutcome(User user, String accessToken, String refreshToken) {
    }
}
