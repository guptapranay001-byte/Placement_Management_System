package com.placement.config;

import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.security.JwtService;
import com.placement.security.UserPrincipal;
import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.io.InputStream;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class Pt011SwaggerAndSqlLoggingTest {

    @Test
    void baseApplicationProperties_disableSwaggerAndSqlLoggingByDefault() throws Exception {
        Properties props = new Properties();
        try (InputStream is = new ClassPathResource("application.properties").getInputStream()) {
            props.load(is);
        }

        assertThat(props.getProperty("spring.jpa.show-sql")).isEqualTo("${JPA_SHOW_SQL:false}");
        assertThat(props.getProperty("spring.jpa.properties.hibernate.format_sql"))
                .isEqualTo("${JPA_FORMAT_SQL:false}");
        assertThat(props.getProperty("springdoc.api-docs.enabled"))
                .isEqualTo("${SPRINGDOC_API_DOCS_ENABLED:false}");
        assertThat(props.getProperty("springdoc.swagger-ui.enabled"))
                .isEqualTo("${SPRINGDOC_SWAGGER_UI_ENABLED:false}");
    }

    @Nested
    @ActiveProfiles("test")
    @SpringBootTest
    @AutoConfigureMockMvc
    class DisabledByDefaultInNonDevContext {

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private ApplicationContext applicationContext;

        @Autowired
        private JwtService jwtService;

        @Autowired
        private UserRepository userRepository;

        @Value("${spring.jpa.show-sql}")
        private boolean showSql;

        @Value("${spring.jpa.properties.hibernate.format_sql:false}")
        private boolean formatSql;

        @Test
        void openApiBeanAndEndpointsAreDisabled_andSqlLoggingDefaultsFalse() throws Exception {
            assertThat(showSql).isFalse();
            assertThat(formatSql).isFalse();
            assertThat(applicationContext.getBeansOfType(OpenAPI.class)).isEmpty();

            mockMvc.perform(get("/v3/api-docs"))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(get("/swagger-ui.html"))
                    .andExpect(status().isUnauthorized());

            User admin = new User();
            admin.setFullName("PT011 Admin");
            admin.setEmail("pt011.disabled@jecrc.ac.in");
            admin.setPassword("encoded");
            admin.setRole(UserRole.SUPER_ADMIN);
            admin.setEnabled(true);
            admin.setEmailVerified(true);
            User saved = userRepository.save(admin);
            String token = jwtService.generateAccessToken(UserPrincipal.from(saved));

            mockMvc.perform(get("/v3/api-docs")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isNotFound())
                    .andExpect(header().string("Content-Security-Policy", containsString("script-src 'self'")))
                    .andExpect(header().string("Content-Security-Policy", containsString("style-src 'self'")))
                    .andExpect(header().string("Content-Security-Policy", not(containsString("'unsafe-inline'"))));
            mockMvc.perform(get("/swagger-ui.html")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @ActiveProfiles({"test", "dev"})
    @SpringBootTest
    @AutoConfigureMockMvc
    class EnabledInDevProfileContext {

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private ApplicationContext applicationContext;

        @Value("${spring.jpa.show-sql}")
        private boolean showSql;

        @Value("${spring.jpa.properties.hibernate.format_sql:false}")
        private boolean formatSql;

        @Test
        void devProfile_enablesOpenApiAndSwaggerUi_whileKeepingSqlLoggingFalseByDefault() throws Exception {
            assertThat(showSql).isFalse();
            assertThat(formatSql).isFalse();
            assertThat(applicationContext.getBeansOfType(OpenAPI.class)).isNotEmpty();

            mockMvc.perform(get("/v3/api-docs"))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/swagger-ui/index.html"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Security-Policy",
                            containsString("script-src 'self' 'unsafe-inline'")))
                    .andExpect(header().string("Content-Security-Policy",
                            containsString("style-src 'self' 'unsafe-inline'")));
        }
    }
}
