package com.placement.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for JWT signing and token lifespans.
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {

    @NotBlank(message = "JWT_SECRET must be set via environment variable or .env")
    private String secret;

    @Positive(message = "app.jwt.access-token-expiration-ms must be positive")
    private long accessTokenExpirationMs = 900_000L;

    @Positive(message = "app.jwt.refresh-token-expiration-ms must be positive")
    private long refreshTokenExpirationMs = 604_800_000L;
}
