package com.placement.auth.service;

import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.config.AdminBootstrapProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapRunnerTest {

    @Mock
    private UserRepository userRepository;

    private PasswordEncoder passwordEncoder;
    private Clock fixedClock;
    private AdminBootstrapProperties properties;
    private AdminBootstrapRunner runner;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        fixedClock = Clock.fixed(Instant.parse("2026-12-18T18:30:00Z"), ZoneOffset.UTC);
        properties = new AdminBootstrapProperties();
        runner = new AdminBootstrapRunner(properties, userRepository, passwordEncoder, fixedClock);
    }

    @Test
    void run_whenBootstrapDisabled_doesNothingEvenWithoutCredentials() {
        properties.setEnabled(false);

        runner.run(new DefaultApplicationArguments());

        verifyNoInteractions(userRepository);
    }

    @Test
    void run_whenBootstrapEnabledAndMissingOrInvalidCredentials_throwsWithoutSaving() {
        properties.setEnabled(true);

        assertThatThrownBy(() -> runner.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ADMIN_BOOTSTRAP_FULL_NAME");

        properties.setFullName("Chief Placement Officer");
        properties.setEmail("invalid-email");
        properties.setPassword("StrongPass@123");
        assertThatThrownBy(() -> runner.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ADMIN_BOOTSTRAP_EMAIL");

        properties.setEmail("tpo@college.edu");
        properties.setPassword("short");
        assertThatThrownBy(() -> runner.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ADMIN_BOOTSTRAP_PASSWORD")
                .hasMessageNotContaining("short");

        verifyNoInteractions(userRepository);
    }

    @Test
    void run_whenAdminAlreadyExists_skipsWithoutModifyingOrSaving() {
        properties.setEnabled(true);
        properties.setFullName("Chief Placement Officer");
        properties.setEmail("tpo@college.edu");
        properties.setPassword("StrongPass@123");

        when(userRepository.existsByRole(UserRole.SUPER_ADMIN)).thenReturn(true);

        runner.run(new DefaultApplicationArguments());

        verify(userRepository, never()).existsByEmail(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void run_whenBootstrapEmailBelongsToExistingAccount_throwsWithoutSaving() {
        properties.setEnabled(true);
        properties.setFullName("Chief Placement Officer");
        properties.setEmail("  HR@Acme.Com  ");
        properties.setPassword("StrongPass@123");

        when(userRepository.existsByRole(UserRole.SUPER_ADMIN)).thenReturn(false);
        when(userRepository.existsByEmail("hr@acme.com")).thenReturn(true);

        assertThatThrownBy(() -> runner.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already exists");

        verify(userRepository, never()).save(any());
    }

    @Test
    void run_whenEnabledAndValid_createsNormalizedBcryptVerifiedAdmin() {
        properties.setEnabled(true);
        properties.setFullName("  Chief Placement Officer  ");
        properties.setEmail("  TPO.Admin@College.EDU ");
        properties.setPassword("StrongAdmin@123");

        when(userRepository.existsByRole(UserRole.SUPER_ADMIN)).thenReturn(false);
        when(userRepository.existsByEmail("tpo.admin@college.edu")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User saved = inv.getArgument(0);
            saved.setId(1L);
            return saved;
        });

        runner.run(new DefaultApplicationArguments());

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());

        User saved = captor.getValue();
        assertThat(saved.getFullName()).isEqualTo("Chief Placement Officer");
        assertThat(saved.getEmail()).isEqualTo("tpo.admin@college.edu");
        assertThat(saved.getPassword()).isNotEqualTo("StrongAdmin@123");
        assertThat(passwordEncoder.matches("StrongAdmin@123", saved.getPassword())).isTrue();
        assertThat(saved.getRole()).isEqualTo(UserRole.SUPER_ADMIN);
        assertThat(saved.isEnabled()).isTrue();
        assertThat(saved.isEmailVerified()).isTrue();
        assertThat(saved.getInstitution()).isNull();
        assertThat(saved.getBranch()).isNull();
        assertThat(saved.getEmailVerifiedAt()).isEqualTo(LocalDateTime.ofInstant(fixedClock.instant(), ZoneOffset.UTC));
    }
}
