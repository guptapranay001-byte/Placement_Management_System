package com.placement.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for in-app and optional asynchronous email notifications.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.notification")
public class NotificationProperties {

    private final Email email = new Email();

    @Getter
    @Setter
    public static class Email {
        /**
         * Master toggle for optional SMTP email delivery (disabled by default).
         */
        private boolean enabled = false;
        private String fromAddress = "noreply@placement.local";
        private String fromName = "Placement Cell Portal";
        private String frontendBaseUrl = "http://localhost:5173";
    }
}
