package com.placement.config;

import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for interview scheduling bounds.
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "app.interview")
public class InterviewProperties {

    @Positive(message = "app.interview.max-duration-minutes must be positive")
    private int maxDurationMinutes = 240;
}
