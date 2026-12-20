package com.placement.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables Spring scheduled background jobs across placement lifecycle tasks.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
