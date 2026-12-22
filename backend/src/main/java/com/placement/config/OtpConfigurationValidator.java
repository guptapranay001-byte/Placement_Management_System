package com.placement.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Resolves the effective OTP HMAC secret (falling back to {@code JWT_SECRET} when {@code AUTH_OTP_SECRET}
 * is absent or blank) and validates required OTP/SMTP settings at startup when verification is enabled.
 */
@Component
public class OtpConfigurationValidator {

    private final OtpProperties otpProperties;
    private final JwtProperties jwtProperties;
    private final String mailHost;
    private final String mailUsername;

    @Autowired
    public OtpConfigurationValidator(
            OtpProperties otpProperties,
            JwtProperties jwtProperties,
            @Value("${spring.mail.host:}") String mailHost,
            @Value("${spring.mail.username:}") String mailUsername
    ) {
        this.otpProperties = otpProperties;
        this.jwtProperties = jwtProperties;
        this.mailHost = mailHost;
        this.mailUsername = mailUsername;
    }

    @PostConstruct
    public void validateAndResolve() {
        String effectiveSecret = resolveEffectiveHashSecret(
                otpProperties.getHashSecret(),
                jwtProperties != null ? jwtProperties.getSecret() : null
        );
        if (effectiveSecret != null) {
            otpProperties.setHashSecret(effectiveSecret);
        }

        if (!otpProperties.isVerificationRequired()) {
            return;
        }

        if (!StringUtils.hasText(effectiveSecret)) {
            throw new IllegalStateException(
                    "OTP hash secret must be configured via AUTH_OTP_SECRET or JWT_SECRET when OTP verification is enabled"
            );
        }
        if (!StringUtils.hasText(mailHost)) {
            throw new IllegalStateException(
                    "SMTP host (MAIL_HOST / spring.mail.host) must be configured when OTP verification is enabled"
            );
        }
        if (!StringUtils.hasText(otpProperties.getFromAddress()) && !StringUtils.hasText(mailUsername)) {
            throw new IllegalStateException(
                    "OTP sender address (AUTH_OTP_EMAIL_FROM or MAIL_USERNAME) must be configured when OTP verification is enabled"
            );
        }
    }

    public static String resolveEffectiveHashSecret(String configuredOtpSecret, String jwtSecret) {
        if (StringUtils.hasText(configuredOtpSecret)) {
            return configuredOtpSecret.trim();
        }
        if (StringUtils.hasText(jwtSecret)) {
            return jwtSecret.trim();
        }
        return null;
    }
}
