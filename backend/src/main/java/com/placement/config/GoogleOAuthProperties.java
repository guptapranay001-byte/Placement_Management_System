package com.placement.config;

import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for optional Google OAuth 2.0 authentication (disabled by default).
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "app.auth.google")
public class GoogleOAuthProperties {

    private boolean enabled = false;

    private String clientId = "";

    private String clientSecret = "";

    private String redirectUri = "http://localhost:8080/api/v1/auth/oauth2/google/callback";

    private String frontendCallbackUrl = "http://localhost:5173/auth/oauth2/callback";

    private String authorizationUri = "https://accounts.google.com/o/oauth2/v2/auth";

    private String tokenUri = "https://oauth2.googleapis.com/token";

    private String jwkSetUri = "https://www.googleapis.com/oauth2/v3/certs";

    @Positive(message = "app.auth.google.handoff-code-ttl-seconds must be positive")
    private long handoffCodeTtlSeconds = 60L;

    @Positive(message = "app.auth.google.state-ttl-seconds must be positive")
    private long stateTtlSeconds = 300L;
}
