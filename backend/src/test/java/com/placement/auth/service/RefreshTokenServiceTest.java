package com.placement.auth.service;

import com.placement.auth.entity.RefreshToken;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.RefreshTokenRepository;
import com.placement.common.exception.TokenRefreshException;
import com.placement.common.util.TokenHashUtil;
import com.placement.config.JwtProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    private RefreshTokenService refreshTokenService;
    private User user;

    @BeforeEach
    void setUp() {
        JwtProperties props = new JwtProperties();
        props.setSecret("dGVzdC1zZWNyZXQ=");
        props.setRefreshTokenExpirationMs(604_800_000L);
        refreshTokenService = new RefreshTokenService(refreshTokenRepository, props);

        user = new User();
        user.setId(42L);
        user.setFullName("Rohan Verma");
        user.setEmail("rohan@college.edu");
        user.setPassword("hashed");
        user.setRole(UserRole.STUDENT);
        user.setEnabled(true);
    }

    @Test
    void issueToken_persistsSha256HashInsteadOfRawToken() {
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        String rawToken = refreshTokenService.issueToken(user);

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());

        RefreshToken saved = captor.getValue();
        assertThat(saved.getTokenHash()).hasSize(64);
        assertThat(saved.getTokenHash()).isNotEqualTo(rawToken);
        assertThat(saved.getTokenHash()).isEqualTo(TokenHashUtil.sha256Hex(rawToken));
        assertThat(saved.isRevoked()).isFalse();
    }

    @Test
    void rotateToken_revokesPreviousTokenAndIssuesReplacement() {
        String oldRaw = "raw-token-value";
        RefreshToken existing = new RefreshToken();
        existing.setId(1L);
        existing.setUser(user);
        existing.setTokenHash(TokenHashUtil.sha256Hex(oldRaw));
        existing.setExpiryDate(Instant.now().plusSeconds(3600));
        existing.setRevoked(false);

        when(refreshTokenRepository.findByTokenHashForUpdate(existing.getTokenHash())).thenReturn(Optional.of(existing));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        RefreshTokenService.RotatedToken rotated = refreshTokenService.rotateToken(oldRaw);

        assertThat(existing.isRevoked()).isTrue();
        assertThat(rotated.user().getId()).isEqualTo(42L);
        assertThat(rotated.refreshToken()).isNotBlank().isNotEqualTo(oldRaw);
        verify(refreshTokenRepository, times(2)).save(any(RefreshToken.class));
    }

    @Test
    void rotateToken_revokedReuseRevokesAllUserTokens() {
        String reusedRaw = "reused-token";
        RefreshToken existing = new RefreshToken();
        existing.setId(2L);
        existing.setUser(user);
        existing.setTokenHash(TokenHashUtil.sha256Hex(reusedRaw));
        existing.setExpiryDate(Instant.now().plusSeconds(3600));
        existing.setRevoked(true);

        when(refreshTokenRepository.findByTokenHashForUpdate(existing.getTokenHash())).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> refreshTokenService.rotateToken(reusedRaw))
                .isInstanceOf(TokenRefreshException.class)
                .hasMessageContaining("revoked");

        verify(refreshTokenRepository).revokeAllActiveTokensByUserId(42L);
    }

    @Test
    void rotateToken_expiredTokenMarksRevokedAndThrows() {
        String expiredRaw = "expired-token";
        RefreshToken existing = new RefreshToken();
        existing.setId(3L);
        existing.setUser(user);
        existing.setTokenHash(TokenHashUtil.sha256Hex(expiredRaw));
        existing.setExpiryDate(Instant.now().minusSeconds(60));
        existing.setRevoked(false);

        when(refreshTokenRepository.findByTokenHashForUpdate(existing.getTokenHash())).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> refreshTokenService.rotateToken(expiredRaw))
                .isInstanceOf(TokenRefreshException.class)
                .hasMessageContaining("expired");

        assertThat(existing.isRevoked()).isTrue();
        verify(refreshTokenRepository).save(existing);
    }

    @Test
    void rotateToken_rejectsUnverifiedStudentWithoutIssuingNewToken() {
        String raw = "pending-student-token";
        user.setEmailVerified(false);
        RefreshToken existing = new RefreshToken();
        existing.setId(4L);
        existing.setUser(user);
        existing.setTokenHash(TokenHashUtil.sha256Hex(raw));
        existing.setExpiryDate(Instant.now().plusSeconds(3600));
        existing.setRevoked(false);

        when(refreshTokenRepository.findByTokenHashForUpdate(existing.getTokenHash())).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> refreshTokenService.rotateToken(raw))
                .isInstanceOf(TokenRefreshException.class)
                .hasMessageContaining("not verified");

        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void issueToken_andRotateToken_useInjectedClockForExpiryAndValidation() {
        JwtProperties props = new JwtProperties();
        props.setSecret("dGVzdC1zZWNyZXQ=");
        props.setRefreshTokenExpirationMs(60_000L);
        Instant fixedNow = Instant.parse("2026-12-21T17:30:00Z");
        Clock fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC);

        RefreshTokenService fixedService = new RefreshTokenService(
                refreshTokenRepository, props, null, fixedClock
        );
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        fixedService.issueToken(user);

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        assertThat(captor.getValue().getExpiryDate()).isEqualTo(fixedNow.plusMillis(60_000L));

        String rawAtBoundary = "boundary-token";
        RefreshToken expiredByClock = new RefreshToken();
        expiredByClock.setId(5L);
        expiredByClock.setUser(user);
        expiredByClock.setTokenHash(TokenHashUtil.sha256Hex(rawAtBoundary));
        expiredByClock.setExpiryDate(fixedNow.minusMillis(1));
        expiredByClock.setRevoked(false);
        when(refreshTokenRepository.findByTokenHashForUpdate(expiredByClock.getTokenHash()))
                .thenReturn(Optional.of(expiredByClock));

        assertThatThrownBy(() -> fixedService.rotateToken(rawAtBoundary))
                .isInstanceOf(TokenRefreshException.class)
                .hasMessageContaining("expired");
        assertThat(expiredByClock.isRevoked()).isTrue();
    }

    @Test
    void purgeExpiredTokens_usesInjectedClockCutoffAndSchedulerHandlesExceptionsSafely() {
        JwtProperties props = new JwtProperties();
        props.setSecret("dGVzdC1zZWNyZXQ=");
        props.setRefreshTokenExpirationMs(604_800_000L);
        Instant fixedNow = Instant.parse("2026-12-21T17:30:00Z");
        Clock fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC);

        RefreshTokenService deterministicService = new RefreshTokenService(
                refreshTokenRepository, props, null, fixedClock
        );
        when(refreshTokenRepository.deleteAllExpiredBefore(fixedNow)).thenReturn(3);

        int purged = deterministicService.purgeExpiredTokens();
        assertThat(purged).isEqualTo(3);
        verify(refreshTokenRepository).deleteAllExpiredBefore(fixedNow);

        RefreshTokenCleanupScheduler scheduler = new RefreshTokenCleanupScheduler(deterministicService);
        scheduler.purgeExpiredTokens();
        verify(refreshTokenRepository, times(2)).deleteAllExpiredBefore(fixedNow);

        RefreshTokenService failingService = mock(RefreshTokenService.class);
        when(failingService.purgeExpiredTokens()).thenThrow(new RuntimeException("DB timeout"));
        RefreshTokenCleanupScheduler resilientScheduler = new RefreshTokenCleanupScheduler(failingService);
        resilientScheduler.purgeExpiredTokens();
        verify(failingService).purgeExpiredTokens();
    }
}
