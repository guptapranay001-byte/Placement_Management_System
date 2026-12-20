package com.placement.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for student registration email OTP generation, hashing, and rate limiting.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.auth.otp")
public class OtpProperties {

    private boolean verificationRequired = false;
    private int length = 6;
    private int expiryMinutes = 5;
    private int maxAttempts = 5;
    private int resendCooldownSeconds = 60;
    private int maxResendsPerWindow = 5;
    private int resendWindowMinutes = 60;
    private String hashSecret;
    private String fromAddress;
    private String fromName = "PlaceTrack Placement Cell";
}
