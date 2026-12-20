package com.placement.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables Spring scheduled background jobs when offer expiry scheduling is active.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "app.offer", name = "expiry-scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
