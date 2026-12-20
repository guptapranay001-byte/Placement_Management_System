package com.placement.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Opt-in, disabled-by-default configuration for controlled first-Admin bootstrap via environment variables.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.auth.admin-bootstrap")
public class AdminBootstrapProperties {

    private boolean enabled = false;
    private String fullName = "";
    private String email = "";
    private String password = "";
}
