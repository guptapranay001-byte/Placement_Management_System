package com.placement.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.mail.MailSenderAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.io.InputStream;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Audit08ProductionSecurityConfigTest {

    @Test
    void productionProperties_requireExplicitDbUsername_andEnforceStarttls() throws Exception {
        Properties baseProps = loadProperties("application.properties");
        Properties prodProps = loadProperties("application-prod.properties");

        // Local development remains compatible without breaking existing MySQL setup
        assertThat(baseProps.getProperty("spring.datasource.username")).isEqualTo("${DB_USERNAME:root}");
        assertThat(baseProps.getProperty("spring.mail.properties.mail.smtp.starttls.enable"))
                .isEqualTo("${MAIL_SMTP_STARTTLS:true}");
        assertThat(baseProps.getProperty("spring.mail.properties.mail.smtp.starttls.required"))
                .isEqualTo("${MAIL_SMTP_STARTTLS_REQUIRED:true}");

        // Production requires explicit DB_USERNAME (no root fallback) and enforces STARTTLS
        assertThat(prodProps.getProperty("spring.datasource.username")).isEqualTo("${DB_USERNAME}");
        assertThat(prodProps.getProperty("springdoc.api-docs.enabled"))
                .isEqualTo("${SPRINGDOC_API_DOCS_ENABLED:false}");
        assertThat(prodProps.getProperty("springdoc.swagger-ui.enabled"))
                .isEqualTo("${SPRINGDOC_SWAGGER_UI_ENABLED:false}");
        assertThat(prodProps.getProperty("spring.mail.properties.mail.smtp.starttls.enable"))
                .isEqualTo("${MAIL_SMTP_STARTTLS:true}");
        assertThat(prodProps.getProperty("spring.mail.properties.mail.smtp.starttls.required"))
                .isEqualTo("${MAIL_SMTP_STARTTLS_REQUIRED:true}");
        assertThat(prodProps.getProperty("server.forward-headers-strategy"))
                .isEqualTo("${SERVER_FORWARD_HEADERS_STRATEGY:native}");
        assertThat(prodProps.getProperty("server.tomcat.remoteip.remote-ip-header"))
                .isEqualTo("${SERVER_TOMCAT_REMOTEIP_HEADER:X-Forwarded-For}");
        assertThat(prodProps.getProperty("server.tomcat.remoteip.protocol-header"))
                .isEqualTo("${SERVER_TOMCAT_REMOTEIP_PROTOCOL_HEADER:X-Forwarded-Proto}");
        assertThat(prodProps.getProperty("server.tomcat.remoteip.protocol-header-https-value"))
                .isEqualTo("${SERVER_TOMCAT_REMOTEIP_HTTPS_VALUE:https}");
        assertThat(prodProps.getProperty("server.tomcat.remoteip.internal-proxies"))
                .isEqualTo("${SERVER_TOMCAT_REMOTEIP_INTERNAL_PROXIES:172\\.28\\.0\\.2}");
        assertThat(prodProps.getProperty("server.shutdown"))
                .isEqualTo("${SERVER_SHUTDOWN:graceful}");
        assertThat(prodProps.getProperty("spring.lifecycle.timeout-per-shutdown-phase"))
                .isEqualTo("${SHUTDOWN_TIMEOUT:30s}");
        assertThat(prodProps.getProperty("spring.datasource.hikari.maximum-pool-size"))
                .isEqualTo("${DB_POOL_MAX_SIZE:15}");
        assertThat(prodProps.getProperty("spring.datasource.hikari.minimum-idle"))
                .isEqualTo("${DB_POOL_MIN_IDLE:5}");
        assertThat(prodProps.getProperty("server.error.include-message"))
                .isEqualTo("never");
        assertThat(prodProps.getProperty("server.error.include-stacktrace"))
                .isEqualTo("never");

        // Verify Spring property resolution in prod fails fast if DB_USERNAME is absent (never falls back to root)
        MutablePropertySources prodSources = new MutablePropertySources();
        prodSources.addFirst(new PropertiesPropertySource("prod", prodProps));
        prodSources.addLast(new PropertiesPropertySource("base", baseProps));
        PropertySourcesPropertyResolver prodResolver = new PropertySourcesPropertyResolver(prodSources);
        assertThatThrownBy(() -> prodResolver.getRequiredProperty("spring.datasource.username"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("DB_USERNAME");
        assertThat(prodResolver.getRequiredProperty("spring.mail.properties.mail.smtp.starttls.required"))
                .isEqualTo("true");
        assertThat(prodResolver.getRequiredProperty("server.forward-headers-strategy"))
                .isEqualTo("native");
        assertThat(prodResolver.getRequiredProperty("server.tomcat.remoteip.internal-proxies"))
                .isEqualTo("172\\.28\\.0\\.2");

        // Verify local dev/default resolution remains compatible with root fallback and enforces STARTTLS by default
        MutablePropertySources devSources = new MutablePropertySources();
        devSources.addFirst(new PropertiesPropertySource("base", baseProps));
        PropertySourcesPropertyResolver devResolver = new PropertySourcesPropertyResolver(devSources);
        assertThat(devResolver.getRequiredProperty("spring.datasource.username")).isEqualTo("root");
        assertThat(devResolver.getRequiredProperty("spring.mail.properties.mail.smtp.starttls.required"))
                .isEqualTo("true");

        // Verify explicit MAIL_SMTP_STARTTLS_REQUIRED=false overrides the default cleanly
        MutablePropertySources overriddenSources = new MutablePropertySources();
        overriddenSources.addFirst(new MapPropertySource("env", Map.of("MAIL_SMTP_STARTTLS_REQUIRED", "false")));
        overriddenSources.addLast(new PropertiesPropertySource("base", baseProps));
        PropertySourcesPropertyResolver overriddenResolver = new PropertySourcesPropertyResolver(overriddenSources);
        assertThat(overriddenResolver.getRequiredProperty("spring.mail.properties.mail.smtp.starttls.required"))
                .isEqualTo("false");

        // Verify explicit DB_USERNAME overrides in prod
        MutablePropertySources configuredProdSources = new MutablePropertySources();
        configuredProdSources.addFirst(new MapPropertySource("env", Map.of("DB_USERNAME", "placetrack_app")));
        configuredProdSources.addLast(new PropertiesPropertySource("prod", prodProps));
        configuredProdSources.addLast(new PropertiesPropertySource("base", baseProps));
        PropertySourcesPropertyResolver configuredProdResolver =
                new PropertySourcesPropertyResolver(configuredProdSources);
        assertThat(configuredProdResolver.getRequiredProperty("spring.datasource.username"))
                .isEqualTo("placetrack_app");
    }

    @Test
    void prodMailSender_enforcesStarttlsRequired_whileTestMailRemainsCompatible() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MailSenderAutoConfiguration.class))
                .withPropertyValues(
                        "spring.mail.host=smtp.example.org",
                        "spring.mail.port=587",
                        "spring.mail.properties.mail.smtp.starttls.enable=true",
                        "spring.mail.properties.mail.smtp.starttls.required=true"
                )
                .run(context -> {
                    JavaMailSenderImpl mailSender = context.getBean(JavaMailSenderImpl.class);
                    assertThat(mailSender.getJavaMailProperties().getProperty("mail.smtp.starttls.enable"))
                            .isEqualTo("true");
                    assertThat(mailSender.getJavaMailProperties().getProperty("mail.smtp.starttls.required"))
                            .isEqualTo("true");
                });

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MailSenderAutoConfiguration.class))
                .withPropertyValues(
                        "spring.mail.host=mock-smtp.test",
                        "spring.mail.properties.mail.smtp.starttls.enable=true",
                        "spring.mail.properties.mail.smtp.starttls.required=false"
                )
                .run(context -> {
                    JavaMailSenderImpl mailSender = context.getBean(JavaMailSenderImpl.class);
                    assertThat(mailSender.getHost()).isEqualTo("mock-smtp.test");
                    assertThat(mailSender.getJavaMailProperties().getProperty("mail.smtp.starttls.required"))
                            .isEqualTo("false");
                });
    }

    private Properties loadProperties(String resourcePath) throws Exception {
        Properties props = new Properties();
        try (InputStream is = new ClassPathResource(resourcePath).getInputStream()) {
            props.load(is);
        }
        return props;
    }
}
