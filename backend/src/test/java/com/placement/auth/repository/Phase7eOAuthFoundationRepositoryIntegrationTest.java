package com.placement.auth.repository;

import com.placement.auth.dto.LoginPortal;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.OAuthHandoffCode;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ActiveProfiles("test")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class Phase7eOAuthFoundationRepositoryIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OAuthHandoffCodeRepository handoffCodeRepository;

    @Test
    void userGoogleSubjectPersistence_enforcesUniquenessAndAllowsMultipleNulls() {
        User localUser1 = buildStudent("local1.cse23@jecrc.ac.in", null);
        User localUser2 = buildStudent("local2.it23@jecrc.ac.in", null);
        userRepository.saveAndFlush(localUser1);
        userRepository.saveAndFlush(localUser2);

        User googleUser = buildStudent("google1.csai23@jecrc.ac.in", "google-sub-12345");
        userRepository.saveAndFlush(googleUser);

        assertThat(userRepository.findByGoogleSubjectId("google-sub-12345"))
                .isPresent()
                .get()
                .extracting(User::getEmail)
                .isEqualTo("google1.csai23@jecrc.ac.in");

        assertThat(userRepository.findByGoogleSubjectIdForUpdate("google-sub-12345"))
                .isPresent()
                .get()
                .extracting(User::getId)
                .isEqualTo(googleUser.getId());

        User duplicateSubjectUser = buildStudent("google2.ece23@jecrc.ac.in", "google-sub-12345");
        assertThatThrownBy(() -> userRepository.saveAndFlush(duplicateSubjectUser))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void handoffCodePersistence_supportsLockedLookupExpiryConsumptionAndCleanup() {
        User user = userRepository.saveAndFlush(buildStudent("oauth.aids23@jecrc.ac.in", "google-sub-999"));
        Instant now = Instant.parse("2026-12-22T10:00:00Z");

        OAuthHandoffCode activeCode = new OAuthHandoffCode();
        activeCode.setCodeHash("a".repeat(64));
        activeCode.setUser(user);
        activeCode.setExpectedPortal(LoginPortal.STUDENT);
        activeCode.setExpiresAt(now.plusSeconds(60));

        OAuthHandoffCode expiredCode = new OAuthHandoffCode();
        expiredCode.setCodeHash("b".repeat(64));
        expiredCode.setUser(user);
        expiredCode.setExpectedPortal(LoginPortal.STUDENT);
        expiredCode.setExpiresAt(now.minusSeconds(10));

        handoffCodeRepository.saveAndFlush(activeCode);
        handoffCodeRepository.saveAndFlush(expiredCode);

        Optional<OAuthHandoffCode> locked = handoffCodeRepository.findByCodeHashForUpdate("a".repeat(64));
        assertThat(locked).isPresent();
        OAuthHandoffCode found = locked.get();
        assertThat(found.getUser().getId()).isEqualTo(user.getId());
        assertThat(found.getExpectedPortal()).isEqualTo(LoginPortal.STUDENT);
        assertThat(found.isExpired(now)).isFalse();
        assertThat(found.isConsumed()).isFalse();
        assertThat(found.getCreatedAt()).isNotNull();

        found.setConsumedAt(now.plusSeconds(5));
        handoffCodeRepository.saveAndFlush(found);
        assertThat(handoffCodeRepository.findByCodeHash("a".repeat(64)).orElseThrow().isConsumed()).isTrue();

        assertThat(handoffCodeRepository.findByCodeHash("b".repeat(64)).orElseThrow().isExpired(now)).isTrue();

        int deleted = handoffCodeRepository.deleteAllExpiredBefore(now);
        assertThat(deleted).isEqualTo(1);
        assertThat(handoffCodeRepository.findByCodeHash("b".repeat(64))).isEmpty();
        assertThat(handoffCodeRepository.findByCodeHash("a".repeat(64))).isPresent();
    }

    private User buildStudent(String email, String googleSubjectId) {
        User user = new User();
        user.setFullName("Test Student");
        user.setEmail(email);
        user.setGoogleSubjectId(googleSubjectId);
        user.setPassword("$2a$10$dummyhashedpasswordvalue000000000000000000000000000000");
        user.setRole(UserRole.STUDENT);
        user.setInstitution(Institution.JECRC_FOUNDATION);
        user.setBranch(DepartmentBranch.CSE);
        user.setEnabled(true);
        user.setEmailVerified(true);
        return user;
    }
}
