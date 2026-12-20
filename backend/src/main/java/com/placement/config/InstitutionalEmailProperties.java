package com.placement.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Feature flags governing institutional email domains accepted during student registration.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.auth.institutional-email")
public class InstitutionalEmailProperties {

    private boolean foundationEnabled = true;
    private boolean universityEnabled = false;
}
