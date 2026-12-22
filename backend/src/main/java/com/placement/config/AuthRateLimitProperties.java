package com.placement.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.List;

/**
 * Configuration properties for in-memory authentication endpoint rate limiting.
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "app.auth.rate-limit")
public class AuthRateLimitProperties {

    private boolean enabled = true;

    private boolean trustForwardedHeaders = false;

    private List<String> trustedProxies = new ArrayList<>();

    @Min(100)
    private int maxTrackedKeys = 10_000;

    @NotNull
    @Valid
    private EndpointLimit login = new EndpointLimit(10, 60);

    @NotNull
    @Valid
    private EndpointLimit loginIp = new EndpointLimit(30, 60);

    @NotNull
    @Valid
    private EndpointLimit register = new EndpointLimit(5, 60);

    @NotNull
    @Valid
    private EndpointLimit verifyEmail = new EndpointLimit(15, 60);

    @NotNull
    @Valid
    private EndpointLimit resendOtp = new EndpointLimit(5, 60);

    @NotNull
    @Valid
    private EndpointLimit refresh = new EndpointLimit(30, 60);

    @NotNull
    @Valid
    private EndpointLimit oauth = new EndpointLimit(20, 60);

    @Getter
    @Setter
    public static class EndpointLimit {

        @Min(1)
        private int maxAttempts;

        @Min(1)
        private long windowSeconds;

        public EndpointLimit() {
        }

        public EndpointLimit(int maxAttempts, long windowSeconds) {
            this.maxAttempts = maxAttempts;
            this.windowSeconds = windowSeconds;
        }
    }
}
