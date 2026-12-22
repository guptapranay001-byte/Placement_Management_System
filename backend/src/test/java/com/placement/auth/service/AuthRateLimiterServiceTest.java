package com.placement.auth.service;

import com.placement.common.exception.TooManyRequestsException;
import com.placement.config.AuthRateLimitProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthRateLimiterServiceTest {

    private MutableClock clock;
    private AuthRateLimitProperties properties;
    private AuthRateLimiterService rateLimiter;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-21T10:00:00Z"));
        properties = new AuthRateLimitProperties();
        properties.setEnabled(true);
        properties.setTrustForwardedHeaders(false);
        properties.setLogin(new AuthRateLimitProperties.EndpointLimit(10, 60));
        properties.setLoginIp(new AuthRateLimitProperties.EndpointLimit(30, 60));
        properties.setRegister(new AuthRateLimitProperties.EndpointLimit(5, 60));
        properties.setVerifyEmail(new AuthRateLimitProperties.EndpointLimit(15, 60));
        properties.setResendOtp(new AuthRateLimitProperties.EndpointLimit(5, 60));
        properties.setRefresh(new AuthRateLimitProperties.EndpointLimit(30, 60));
        rateLimiter = new AuthRateLimiterService(properties, clock);
    }

    @Test
    void login_allowsUpToLimitAndRejectsExceedingAttempt() {
        MockHttpServletRequest req = requestFrom("192.168.1.10");
        for (int i = 0; i < 10; i++) {
            rateLimiter.checkLogin(req, "student.it27@jecrc.ac.in");
        }
        assertThatThrownBy(() -> rateLimiter.checkLogin(req, "student.it27@jecrc.ac.in"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void login_resetsAfterConfiguredTimeWindow() {
        MockHttpServletRequest req = requestFrom("192.168.1.10");
        for (int i = 0; i < 10; i++) {
            rateLimiter.checkLogin(req, "student.it27@jecrc.ac.in");
        }
        assertThatThrownBy(() -> rateLimiter.checkLogin(req, "student.it27@jecrc.ac.in"))
                .isInstanceOf(TooManyRequestsException.class);

        // Just before window expiry (59s) still blocked; at 60s window resets cleanly
        clock.advanceSeconds(59);
        assertThatThrownBy(() -> rateLimiter.checkLogin(req, "student.it27@jecrc.ac.in"))
                .isInstanceOf(TooManyRequestsException.class);

        clock.advanceSeconds(1);
        rateLimiter.checkLogin(req, "student.it27@jecrc.ac.in");
    }

    @Test
    void differentIpAddressesHaveIndependentLimits() {
        MockHttpServletRequest ip1 = requestFrom("10.0.0.1");
        MockHttpServletRequest ip2 = requestFrom("10.0.0.2");

        for (int i = 0; i < 10; i++) {
            rateLimiter.checkLogin(ip1, "student.it27@jecrc.ac.in");
        }
        assertThatThrownBy(() -> rateLimiter.checkLogin(ip1, "student.it27@jecrc.ac.in"))
                .isInstanceOf(TooManyRequestsException.class);

        rateLimiter.checkLogin(ip2, "student.it27@jecrc.ac.in");
    }

    @Test
    void login_normalizesEmailAcrossCaseAndWhitespace() {
        MockHttpServletRequest req = requestFrom("192.168.1.20");
        for (int i = 0; i < 5; i++) {
            rateLimiter.checkLogin(req, "  Student.IT27@JECRC.AC.IN  ");
        }
        for (int i = 0; i < 5; i++) {
            rateLimiter.checkLogin(req, "student.it27@jecrc.ac.in");
        }
        assertThatThrownBy(() -> rateLimiter.checkLogin(req, "STUDENT.IT27@jecrc.ac.in"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void concurrentRequests_cannotExceedConfiguredLimit() throws Exception {
        MockHttpServletRequest req = requestFrom("192.168.1.30");
        int totalThreads = 24;
        ExecutorService executor = Executors.newFixedThreadPool(8);
        CountDownLatch ready = new CountDownLatch(totalThreads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger allowed = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();

        for (int i = 0; i < totalThreads; i++) {
            executor.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    rateLimiter.checkLogin(req, "concurrent@jecrc.ac.in");
                    allowed.incrementAndGet();
                } catch (TooManyRequestsException ex) {
                    rejected.incrementAndGet();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            });
        }

        ready.await(5, TimeUnit.SECONDS);
        start.countDown();
        executor.shutdown();
        executor.awaitTermination(5, TimeUnit.SECONDS);

        assertThat(allowed.get()).isEqualTo(10);
        assertThat(rejected.get()).isEqualTo(14);
    }

    @Test
    void registerAndRefreshLimits_workIndependently() {
        MockHttpServletRequest req = requestFrom("192.168.1.40");

        for (int i = 0; i < 5; i++) {
            rateLimiter.checkRegister(req);
        }
        assertThatThrownBy(() -> rateLimiter.checkRegister(req))
                .isInstanceOf(TooManyRequestsException.class);

        // Same IP's refresh and login buckets remain unaffected
        for (int i = 0; i < 30; i++) {
            rateLimiter.checkRefresh(req);
        }
        assertThatThrownBy(() -> rateLimiter.checkRefresh(req))
                .isInstanceOf(TooManyRequestsException.class);

        rateLimiter.checkLogin(req, "other@jecrc.ac.in");
    }

    @Test
    void disabledConfiguration_permitsRequestsWithoutLimiting() {
        properties.setEnabled(false);
        MockHttpServletRequest req = requestFrom("192.168.1.50");

        for (int i = 0; i < 25; i++) {
            rateLimiter.checkLogin(req, "test@jecrc.ac.in");
            rateLimiter.checkRegister(req);
            rateLimiter.checkRefresh(req);
        }
        assertThat(rateLimiter.trackedBucketCount()).isZero();
    }

    @Test
    void untrustedXForwardedForHeaders_cannotBypassLimits_andTrustedProxyWorks() {
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest spoofed = requestFrom("203.0.113.5");
            spoofed.addHeader("X-Forwarded-For", "198.51.100." + i);
            rateLimiter.checkRegister(spoofed);
        }

        MockHttpServletRequest sixthAttempt = requestFrom("203.0.113.5");
        sixthAttempt.addHeader("X-Forwarded-For", "198.51.100.99");
        assertThatThrownBy(() -> rateLimiter.checkRegister(sixthAttempt))
                .isInstanceOf(TooManyRequestsException.class);

        // Trusted proxy with normal single-hop chain and untrusted immediate remote address
        properties.setTrustForwardedHeaders(true);
        properties.setTrustedProxies(List.of("10.10.0.1", "10.10.0.2"));

        MockHttpServletRequest viaProxy1 = requestFrom("10.10.0.1");
        viaProxy1.addHeader("X-Forwarded-For", "198.51.100.10");
        MockHttpServletRequest viaProxy2 = requestFrom("10.10.0.1");
        viaProxy2.addHeader("X-Forwarded-For", "198.51.100.11");

        for (int i = 0; i < 5; i++) {
            rateLimiter.checkRegister(viaProxy1);
        }
        assertThatThrownBy(() -> rateLimiter.checkRegister(viaProxy1))
                .isInstanceOf(TooManyRequestsException.class);
        rateLimiter.checkRegister(viaProxy2);

        // Untrusted immediate remote address cannot spoof via X-Forwarded-For even when trustForwardedHeaders=true
        MockHttpServletRequest untrustedRemote = requestFrom("203.0.113.77");
        untrustedRemote.addHeader("X-Forwarded-For", "198.51.100.200");
        assertThat(rateLimiter.resolveClientIp(untrustedRemote)).isEqualTo("203.0.113.77");
    }

    @Test
    void forwardedChainResolution_parsesRightToLeft_andRejectsMalformedOrAmbiguousChains() {
        properties.setTrustForwardedHeaders(true);
        properties.setTrustedProxies(List.of("10.10.0.1", "10.10.0.2"));

        // 1. Spoofed leftmost address added by attacker before trusted proxy appends real client IP
        MockHttpServletRequest spoofedLeftmost = requestFrom("10.10.0.1");
        spoofedLeftmost.addHeader("X-Forwarded-For", "203.0.113.99, 198.51.100.25");
        assertThat(rateLimiter.resolveClientIp(spoofedLeftmost)).isEqualTo("198.51.100.25");

        // Spoofing different leftmost IPs still hits the exact same real client bucket (198.51.100.25)
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest req = requestFrom("10.10.0.1");
            req.addHeader("X-Forwarded-For", "203.0.113." + (10 + i) + ", 198.51.100.25");
            rateLimiter.checkRegister(req);
        }
        MockHttpServletRequest blockedAttempt = requestFrom("10.10.0.1");
        blockedAttempt.addHeader("X-Forwarded-For", "203.0.113.250, 198.51.100.25");
        assertThatThrownBy(() -> rateLimiter.checkRegister(blockedAttempt))
                .isInstanceOf(TooManyRequestsException.class);

        // 2. Multiple trusted proxies on the right are skipped to find the first untrusted IP
        MockHttpServletRequest multiProxy = requestFrom("10.10.0.1");
        multiProxy.addHeader("X-Forwarded-For", "203.0.113.10, 198.51.100.44, 10.10.0.2");
        assertThat(rateLimiter.resolveClientIp(multiProxy)).isEqualTo("198.51.100.44");

        // 3. Malformed IP or out-of-range octet rejected safely -> falls back to directIp
        MockHttpServletRequest malformedHop = requestFrom("10.10.0.1");
        malformedHop.addHeader("X-Forwarded-For", "999.999.999.999, 10.10.0.2");
        assertThat(rateLimiter.resolveClientIp(malformedHop)).isEqualTo("10.10.0.1");

        MockHttpServletRequest hostnameHop = requestFrom("10.10.0.1");
        hostnameHop.addHeader("X-Forwarded-For", "evil.example.com");
        assertThat(rateLimiter.resolveClientIp(hostnameHop)).isEqualTo("10.10.0.1");

        // 4. Ambiguous trailing/empty hops or multiple X-Forwarded-For headers rejected safely
        MockHttpServletRequest trailingComma = requestFrom("10.10.0.1");
        trailingComma.addHeader("X-Forwarded-For", "198.51.100.55, ");
        assertThat(rateLimiter.resolveClientIp(trailingComma)).isEqualTo("10.10.0.1");

        MockHttpServletRequest multipleHeaders = requestFrom("10.10.0.1");
        multipleHeaders.addHeader("X-Forwarded-For", "198.51.100.55");
        multipleHeaders.addHeader("X-Forwarded-For", "198.51.100.56");
        assertThat(rateLimiter.resolveClientIp(multipleHeaders)).isEqualTo("10.10.0.1");

        // 5. All hops trusted -> falls back cleanly to directIp
        MockHttpServletRequest allTrusted = requestFrom("10.10.0.1");
        allTrusted.addHeader("X-Forwarded-For", "10.10.0.2, 10.10.0.1");
        assertThat(rateLimiter.resolveClientIp(allTrusted)).isEqualTo("10.10.0.1");
    }

    @Test
    void staleEntriesAreCleanedUpAfterWindowExpires_andMaxKeysPreventsMemoryExhaustion() {
        for (int i = 0; i < 5; i++) {
            rateLimiter.checkRegister(requestFrom("192.0.2." + i));
        }
        assertThat(rateLimiter.trackedBucketCount()).isEqualTo(5);

        clock.advanceSeconds(61);
        int removed = rateLimiter.cleanupStaleEntries();
        assertThat(removed).isEqualTo(5);
        assertThat(rateLimiter.trackedBucketCount()).isZero();

        // Bound maxTrackedKeys to prevent attacker key flooding
        properties.setMaxTrackedKeys(100);
        for (int i = 0; i < 100; i++) {
            rateLimiter.checkRegister(requestFrom("172.16.0." + i));
        }
        assertThat(rateLimiter.trackedBucketCount()).isEqualTo(100);
        assertThatThrownBy(() -> rateLimiter.checkRegister(requestFrom("172.16.1.1")))
                .isInstanceOf(TooManyRequestsException.class);
        assertThat(rateLimiter.trackedBucketCount()).isEqualTo(100);

        // Once those buckets expire, capacity cleanup automatically reclaims them before rejecting new keys
        clock.advanceSeconds(61);
        rateLimiter.checkRegister(requestFrom("172.16.1.2"));
        assertThat(rateLimiter.trackedBucketCount()).isEqualTo(1);
    }

    @Test
    void concurrentNewKeyFlooding_neverExceedsMaxTrackedKeysHardBound() throws Exception {
        properties.setMaxTrackedKeys(100);
        int totalThreads = 32;
        int keysPerThread = 10;
        ExecutorService executor = Executors.newFixedThreadPool(8);
        CountDownLatch ready = new CountDownLatch(totalThreads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger allowed = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();

        for (int t = 0; t < totalThreads; t++) {
            final int threadId = t;
            executor.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    for (int k = 0; k < keysPerThread; k++) {
                        try {
                            rateLimiter.checkRegister(requestFrom("10.50." + threadId + "." + k));
                            allowed.incrementAndGet();
                        } catch (TooManyRequestsException ex) {
                            rejected.incrementAndGet();
                        }
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            });
        }

        ready.await(5, TimeUnit.SECONDS);
        start.countDown();
        executor.shutdown();
        executor.awaitTermination(5, TimeUnit.SECONDS);

        assertThat(rateLimiter.trackedBucketCount()).isLessThanOrEqualTo(100);
        assertThat(allowed.get()).isEqualTo(100);
        assertThat(rejected.get()).isEqualTo(totalThreads * keysPerThread - 100);
    }

    @Test
    void login_changingEmailAddressesDoesNotBypassPerIpLimit() {
        properties.setLoginIp(new AuthRateLimitProperties.EndpointLimit(12, 60));
        MockHttpServletRequest attacker = requestFrom("198.51.100.77");

        for (int i = 0; i < 12; i++) {
            rateLimiter.checkLogin(attacker, "victim" + i + ".it27@jecrc.ac.in");
        }

        assertThatThrownBy(() -> rateLimiter.checkLogin(attacker, "victim999.it27@jecrc.ac.in"))
                .isInstanceOf(TooManyRequestsException.class)
                .hasMessageContaining("network address");

        // Another IP remains unaffected and still enforces per-(IP, email) limit
        MockHttpServletRequest legitimate = requestFrom("198.51.100.88");
        for (int i = 0; i < 10; i++) {
            rateLimiter.checkLogin(legitimate, "student.it27@jecrc.ac.in");
        }
        assertThatThrownBy(() -> rateLimiter.checkLogin(legitimate, "student.it27@jecrc.ac.in"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void verifyEmailAndResendOtp_enforceIndependentIpLimits() {
        MockHttpServletRequest req = requestFrom("192.0.2.55");

        for (int i = 0; i < 15; i++) {
            rateLimiter.checkVerifyEmail(req);
        }
        assertThatThrownBy(() -> rateLimiter.checkVerifyEmail(req))
                .isInstanceOf(TooManyRequestsException.class);

        for (int i = 0; i < 5; i++) {
            rateLimiter.checkResendOtp(req);
        }
        assertThatThrownBy(() -> rateLimiter.checkResendOtp(req))
                .isInstanceOf(TooManyRequestsException.class);

        // Other IP continues working within limits
        MockHttpServletRequest other = requestFrom("192.0.2.56");
        rateLimiter.checkVerifyEmail(other);
        rateLimiter.checkResendOtp(other);
    }

    private MockHttpServletRequest requestFrom(String remoteAddr) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr(remoteAddr);
        return req;
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        private void advanceSeconds(long seconds) {
            this.current = this.current.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
