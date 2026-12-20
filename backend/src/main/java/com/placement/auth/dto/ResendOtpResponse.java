package com.placement.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ResendOtpResponse {

    private final boolean sent;
    private final Instant expiresAt;
    private final int cooldownSeconds;
}
