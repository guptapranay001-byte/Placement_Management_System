package com.placement.auth.service;

import com.placement.common.exception.TooManyRequestsException;
import com.placement.common.util.EmailNormalizer;
import com.placement.config.AuthRateLimitProperties;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * Thread-safe in-memory sliding-window rate limiter protecting public authentication endpoints.
 */
@Service
@RequiredArgsConstructor
public class AuthRateLimiterService {

    private static final int CLEANUP_INTERVAL_REQUESTS = 128;
    private static final int MAX_IP_LENGTH = 45;
    private static final Pattern IPV4_LITERAL_PATTERN = Pattern.compile(
            "^(?:(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)\\.){3}(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)$"
    );
    private static final Pattern IPV6_CHAR_PATTERN = Pattern.compile("^[0-9a-fA-F:.]+$");

    private final AuthRateLimitProperties properties;
    private final Clock clock;

    private final ConcurrentHashMap<String, BucketState> buckets = new ConcurrentHashMap<>();
    private final AtomicInteger requestCounter = new AtomicInteger(0);
    private final Object newKeyLock = new Object();

    public void checkLogin(HttpServletRequest request, String email) {
        if (!properties.isEnabled()) {
            return;
        }
        String clientIp = resolveClientIp(request);
        enforceLimit(
                "login-ip:" + clientIp,
                properties.getLoginIp(),
                "Too many login attempts from this network address. Please wait before trying again."
        );
        String normalizedEmail = EmailNormalizer.normalize(email);
        String emailKey = StringUtils.hasText(normalizedEmail) ? normalizedEmail : "_";
        enforceLimit(
                "login:" + clientIp + ":" + emailKey,
                properties.getLogin(),
                "Too many login attempts. Please wait before trying again."
        );
    }

    public void checkRegister(HttpServletRequest request) {
        if (!properties.isEnabled()) {
            return;
        }
        String clientIp = resolveClientIp(request);
        enforceLimit(
                "register:" + clientIp,
                properties.getRegister(),
                "Too many registration attempts from this network address. Please wait before trying again."
        );
    }

    public void checkVerifyEmail(HttpServletRequest request) {
        if (!properties.isEnabled()) {
            return;
        }
        String clientIp = resolveClientIp(request);
        enforceLimit(
                "verify-email:" + clientIp,
                properties.getVerifyEmail(),
                "Too many email verification attempts from this network address. Please wait before trying again."
        );
    }

    public void checkResendOtp(HttpServletRequest request) {
        if (!properties.isEnabled()) {
            return;
        }
        String clientIp = resolveClientIp(request);
        enforceLimit(
                "resend-otp:" + clientIp,
                properties.getResendOtp(),
                "Too many OTP resend attempts from this network address. Please wait before trying again."
        );
    }

    public void checkGoogleOAuth(HttpServletRequest request) {
        if (!properties.isEnabled()) {
            return;
        }
        String clientIp = resolveClientIp(request);
        enforceLimit(
                "oauth-google:" + clientIp,
                properties.getOauth(),
                "Too many Google OAuth requests from this network address. Please wait before trying again."
        );
    }

    public void checkRefresh(HttpServletRequest request) {
        if (!properties.isEnabled()) {
            return;
        }
        String clientIp = resolveClientIp(request);
        enforceLimit(
                "refresh:" + clientIp,
                properties.getRefresh(),
                "Too many token refresh attempts. Please wait before trying again."
        );
    }

    public int cleanupStaleEntries() {
        Instant now = clock.instant();
        int removed = 0;
        for (String key : buckets.keySet()) {
            final boolean[] wasRemoved = {false};
            buckets.computeIfPresent(key, (k, bucket) -> {
                Instant cutoff = now.minusSeconds(bucket.windowSeconds);
                pruneExpired(bucket.timestamps, cutoff);
                if (bucket.timestamps.isEmpty()) {
                    wasRemoved[0] = true;
                    return null;
                }
                return bucket;
            });
            if (wasRemoved[0]) {
                removed++;
            }
        }
        return removed;
    }

    int trackedBucketCount() {
        return buckets.size();
    }

    String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String remoteAddr = normalizeIpCandidate(request.getRemoteAddr());
        String directIp = remoteAddr != null ? remoteAddr : "unknown";

        if (!properties.isTrustForwardedHeaders() || !isTrustedProxy(directIp)) {
            return directIp;
        }

        Enumeration<String> headerValues = request.getHeaders("X-Forwarded-For");
        if (headerValues == null || !headerValues.hasMoreElements()) {
            return directIp;
        }

        List<String> headerLines = new ArrayList<>(2);
        while (headerValues.hasMoreElements()) {
            String value = headerValues.nextElement();
            if (value != null) {
                headerLines.add(value);
            }
        }
        if (headerLines.size() != 1 || !StringUtils.hasText(headerLines.get(0))) {
            return directIp;
        }

        String[] hops = headerLines.get(0).split(",", -1);
        for (String hop : hops) {
            if (!StringUtils.hasText(hop)) {
                return directIp;
            }
        }

        for (int i = hops.length - 1; i >= 0; i--) {
            String hopIp = normalizeIpCandidate(hops[i]);
            if (hopIp == null) {
                return directIp;
            }
            if (!isTrustedProxy(hopIp)) {
                return hopIp;
            }
        }
        return directIp;
    }

    private void enforceLimit(
            String key,
            AuthRateLimitProperties.EndpointLimit limit,
            String errorMessage
    ) {
        if (requestCounter.incrementAndGet() % CLEANUP_INTERVAL_REQUESTS == 0) {
            cleanupStaleEntries();
        }

        Instant now = clock.instant();
        Instant cutoff = now.minusSeconds(limit.getWindowSeconds());
        boolean[] allowed = {false};

        BucketState updated = buckets.computeIfPresent(key, (k, bucket) -> {
            bucket.windowSeconds = limit.getWindowSeconds();
            pruneExpired(bucket.timestamps, cutoff);
            if (bucket.timestamps.size() < limit.getMaxAttempts()) {
                bucket.timestamps.addLast(now);
                allowed[0] = true;
            }
            return bucket;
        });

        if (updated == null) {
            synchronized (newKeyLock) {
                if (!buckets.containsKey(key) && buckets.size() >= properties.getMaxTrackedKeys()) {
                    cleanupStaleEntries();
                    if (!buckets.containsKey(key) && buckets.size() >= properties.getMaxTrackedKeys()) {
                        throw new TooManyRequestsException(errorMessage);
                    }
                }
                buckets.compute(key, (k, existing) -> {
                    BucketState bucket = existing != null ? existing : new BucketState(limit.getWindowSeconds());
                    bucket.windowSeconds = limit.getWindowSeconds();
                    pruneExpired(bucket.timestamps, cutoff);
                    if (bucket.timestamps.size() < limit.getMaxAttempts()) {
                        bucket.timestamps.addLast(now);
                        allowed[0] = true;
                    }
                    return bucket;
                });
            }
        }

        if (!allowed[0]) {
            throw new TooManyRequestsException(errorMessage);
        }
    }

    private void pruneExpired(Deque<Instant> timestamps, Instant cutoff) {
        while (!timestamps.isEmpty() && !timestamps.peekFirst().isAfter(cutoff)) {
            timestamps.removeFirst();
        }
    }

    private boolean isTrustedProxy(String ip) {
        if (!StringUtils.hasText(ip) || "unknown".equals(ip)) {
            return false;
        }
        List<String> trusted = properties.getTrustedProxies();
        if (trusted == null || trusted.isEmpty()) {
            return false;
        }
        for (String proxy : trusted) {
            String normalizedProxy = normalizeIpCandidate(proxy);
            if (normalizedProxy != null && normalizedProxy.equals(ip)) {
                return true;
            }
        }
        return false;
    }

    private String normalizeIpCandidate(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > MAX_IP_LENGTH) {
            return null;
        }
        if (IPV4_LITERAL_PATTERN.matcher(trimmed).matches()) {
            return trimmed;
        }
        if (trimmed.contains(":") && IPV6_CHAR_PATTERN.matcher(trimmed).matches()) {
            try {
                return InetAddress.getByName(trimmed).getHostAddress();
            } catch (UnknownHostException ignored) {
                return null;
            }
        }
        return null;
    }

    private static final class BucketState {
        private final Deque<Instant> timestamps = new ArrayDeque<>();
        private long windowSeconds;

        private BucketState(long windowSeconds) {
            this.windowSeconds = windowSeconds;
        }
    }
}
