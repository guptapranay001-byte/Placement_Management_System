package com.placement.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class Phase7eGoogleOAuthPropertiesTest {

    @Test
    void googleOAuthProperties_areDisabledByDefaultWithSafeTtls() {
        GoogleOAuthProperties props = new GoogleOAuthProperties();

        assertThat(props.isEnabled()).isFalse();
        assertThat(props.getClientId()).isEmpty();
        assertThat(props.getClientSecret()).isEmpty();
        assertThat(props.getRedirectUri()).isEqualTo("http://localhost:8080/api/v1/auth/oauth2/google/callback");
        assertThat(props.getHandoffCodeTtlSeconds()).isEqualTo(60L);
        assertThat(props.getStateTtlSeconds()).isEqualTo(300L);
    }

    @Test
    void propertiesFiles_disableGoogleOAuthByDefault_andPreserveValidateDdlAuto() throws Exception {
        Properties baseProps = loadProperties("application.properties");
        Properties prodProps = loadProperties("application-prod.properties");
        Properties testProps = loadProperties("application-test.properties");

        assertThat(baseProps.getProperty("app.auth.google.enabled")).isEqualTo("${GOOGLE_OAUTH_ENABLED:false}");
        assertThat(prodProps.getProperty("app.auth.google.enabled")).isEqualTo("${GOOGLE_OAUTH_ENABLED:false}");
        assertThat(testProps.getProperty("app.auth.google.enabled")).isEqualTo("false");

        assertThat(baseProps.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("${JPA_DDL_AUTO:validate}");
        assertThat(prodProps.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("${JPA_DDL_AUTO:validate}");
    }

    private Properties loadProperties(String resourcePath) throws Exception {
        Properties props = new Properties();
        try (InputStream is = new ClassPathResource(resourcePath).getInputStream()) {
            props.load(is);
        }
        return props;
    }
}
