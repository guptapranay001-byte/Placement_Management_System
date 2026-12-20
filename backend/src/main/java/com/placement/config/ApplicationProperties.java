package com.placement.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configurable rules for placement drive applications.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app.application")
public class ApplicationProperties {

    private boolean requireActiveResume = false;
}
