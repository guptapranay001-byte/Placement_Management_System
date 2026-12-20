package com.placement.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

/**
 * Authentication response payload containing JWT tokens or pending email-verification metadata.
 */
@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AuthResponse {

    private final String accessToken;
    private final String refreshToken;
    private final String tokenType;
    private final long expiresIn;
    private final boolean verificationRequired;
    private final Instant verificationExpiresAt;
    private final UserSummaryResponse user;
}
