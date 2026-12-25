package com.placement.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OtpConfigurationValidatorTest {

    private static final String JWT_SECRET_VALUE = "test-jwt-fallback-secret-value-256-bits-long";
    private static final String DEDICATED_OTP_SECRET = "dedicated-otp-hmac-secret-value-256-bits-long";

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withPropertyValues(
                    "MAIL_HOST=",
                    "MAIL_USERNAME=",
                    "AUTH_OTP_EMAIL_FROM=",
                    "AUTH_OTP_SECRET="
            )
            .withUserConfiguration(OtpConfigTestApp.class, OtpConfigurationValidator.class);

    @Configuration
    @EnableConfigurationProperties({OtpProperties.class, JwtProperties.class})
    static class OtpConfigTestApp {
    }

    @Test
    void explicitAuthOtpSecret_takesPrecedenceOverJwtSecret() {
        OtpProperties otp = enabledOtpProperties(DEDICATED_OTP_SECRET, "noreply@jecrc.ac.in");
        JwtProperties jwt = jwtProperties(JWT_SECRET_VALUE);

        new OtpConfigurationValidator(otp, jwt, "smtp.jecrc.ac.in", "").validateAndResolve();

        assertThat(otp.getHashSecret()).isEqualTo(DEDICATED_OTP_SECRET);
    }

    @Test
    void missingEmptyAndWhitespaceOtpSecret_fallBackToJwtSecretSafely() {
        JwtProperties jwt = jwtProperties("  " + JWT_SECRET_VALUE + "  ");

        for (String candidate : new String[]{null, "", "   \t\n  "}) {
            OtpProperties otp = enabledOtpProperties(candidate, "noreply@jecrc.ac.in");
            new OtpConfigurationValidator(otp, jwt, "smtp.jecrc.ac.in", "").validateAndResolve();
            assertThat(otp.getHashSecret()).isEqualTo(JWT_SECRET_VALUE);
        }
    }

    @Test
    void missingBothSecrets_failsClearlyWhenVerificationIsEnabled() {
        OtpProperties otp = enabledOtpProperties("   ", "noreply@jecrc.ac.in");
        JwtProperties jwt = jwtProperties("  ");

        OtpConfigurationValidator validator = new OtpConfigurationValidator(otp, jwt, "smtp.jecrc.ac.in", "");
        assertThatThrownBy(validator::validateAndResolve)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("OTP hash secret must be configured");
    }

    @Test
    void verificationEnabled_requiresValidSmtpHostAndSenderAddress() {
        OtpProperties missingHostOtp = enabledOtpProperties(DEDICATED_OTP_SECRET, "noreply@jecrc.ac.in");
        OtpConfigurationValidator missingHost = new OtpConfigurationValidator(
                missingHostOtp, jwtProperties(JWT_SECRET_VALUE), "   ", ""
        );
        assertThatThrownBy(missingHost::validateAndResolve)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SMTP host");

        OtpProperties missingSenderOtp = enabledOtpProperties(DEDICATED_OTP_SECRET, "  ");
        OtpConfigurationValidator missingSender = new OtpConfigurationValidator(
                missingSenderOtp, jwtProperties(JWT_SECRET_VALUE), "smtp.jecrc.ac.in", ""
        );
        assertThatThrownBy(missingSender::validateAndResolve)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("OTP sender address");

        // MAIL_USERNAME satisfies sender address fallback cleanly
        OtpProperties usernameFallbackOtp = enabledOtpProperties(DEDICATED_OTP_SECRET, "");
        new OtpConfigurationValidator(
                usernameFallbackOtp, jwtProperties(JWT_SECRET_VALUE), "smtp.jecrc.ac.in", "mailer@jecrc.ac.in"
        ).validateAndResolve();
    }

    @Test
    void productionProfile_enablesOtpVerificationAndFailsFastWithoutSmtpOrSecret() {
        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "DB_PASSWORD=test-db-pass",
                        "JWT_SECRET=" + JWT_SECRET_VALUE,
                        "AUTH_OTP_SECRET="
                )
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasRootCauseInstanceOf(IllegalStateException.class)
                            .hasStackTraceContaining("SMTP host");
                });

        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "DB_PASSWORD=test-db-pass",
                        "JWT_SECRET=" + JWT_SECRET_VALUE,
                        "AUTH_OTP_SECRET=   ",
                        "MAIL_HOST=smtp.jecrc.ac.in",
                        "MAIL_USERNAME=placement-noreply@jecrc.ac.in"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    OtpProperties resolved = context.getBean(OtpProperties.class);
                    assertThat(resolved.isVerificationRequired()).isTrue();
                    assertThat(resolved.getHashSecret()).isEqualTo(JWT_SECRET_VALUE);
                });
    }

    @Test
    void verificationDisabledLocalWorkflow_remainsFunctionalWithoutSmtp() {
        contextRunner
                .withPropertyValues(
                        "DB_PASSWORD=test-db-pass",
                        "JWT_SECRET=" + JWT_SECRET_VALUE,
                        "AUTH_OTP_VERIFICATION_REQUIRED=false",
                        "AUTH_OTP_SECRET="
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    OtpProperties resolved = context.getBean(OtpProperties.class);
                    assertThat(resolved.isVerificationRequired()).isFalse();
                    assertThat(resolved.getHashSecret()).isEqualTo(JWT_SECRET_VALUE);
                });
    }

    private static OtpProperties enabledOtpProperties(String hashSecret, String fromAddress) {
        OtpProperties otp = new OtpProperties();
        otp.setVerificationRequired(true);
        otp.setHashSecret(hashSecret);
        otp.setFromAddress(fromAddress);
        return otp;
    }

    private static JwtProperties jwtProperties(String secret) {
        JwtProperties jwt = new JwtProperties();
        jwt.setSecret(secret);
        return jwt;
    }
}
