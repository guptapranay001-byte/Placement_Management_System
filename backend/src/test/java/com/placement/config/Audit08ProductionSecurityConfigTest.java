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
                .isEqualTo("${MAIL_SMTP_STARTTLS_REQUIRED:false}");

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

        // Verify Spring property resolution in prod fails fast if DB_USERNAME is absent (never falls back to root)
        MutablePropertySources prodSources = new MutablePropertySources();
        prodSources.addFirst(new PropertiesPropertySource("prod", prodProps));
        prodSources.addLast(new PropertiesPropertySource("base", baseProps));
        PropertySourcesPropertyResolver prodResolver = new PropertySourcesPropertyResolver(prodSources);
        assertThatThrownBy(() -> prodResolver.getRequiredProperty("spring.datasource.username"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("DB_USERNAME");

        // Verify local dev/default resolution remains compatible with root fallback
        MutablePropertySources devSources = new MutablePropertySources();
        devSources.addFirst(new PropertiesPropertySource("base", baseProps));
        PropertySourcesPropertyResolver devResolver = new PropertySourcesPropertyResolver(devSources);
        assertThat(devResolver.getRequiredProperty("spring.datasource.username")).isEqualTo("root");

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
