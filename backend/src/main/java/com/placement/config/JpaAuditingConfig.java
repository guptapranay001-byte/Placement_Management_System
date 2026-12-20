package com.placement.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Enables JPA auditing hooks for entities across feature modules.
 */
@Configuration
@EnableJpaAuditing
public class JpaAuditingConfig {
}
