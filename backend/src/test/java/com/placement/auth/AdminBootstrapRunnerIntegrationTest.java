package com.placement.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.auth.service.AdminBootstrapRunner;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:admin_bootstrap_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "app.auth.admin-bootstrap.enabled=true",
        "app.auth.admin-bootstrap.full-name=  Chief Placement Officer ",
        "app.auth.admin-bootstrap.email=  TPO.Admin@PlaceTrack.edu  ",
        "app.auth.admin-bootstrap.password=AdminBoot@2026"
})
@Transactional
class AdminBootstrapRunnerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AdminBootstrapRunner adminBootstrapRunner;

    @Test
    void startupBootstrap_createsIdempotentVerifiedAdminAndEnablesAdminLogin() throws Exception {
        List<User> admins = userRepository.findAll().stream()
                .filter(u -> u.getRole() == UserRole.SUPER_ADMIN)
                .toList();
        assertThat(admins).hasSize(1);

        User admin = admins.get(0);
        assertThat(admin.getFullName()).isEqualTo("Chief Placement Officer");
        assertThat(admin.getEmail()).isEqualTo("tpo.admin@placetrack.edu");
        assertThat(passwordEncoder.matches("AdminBoot@2026", admin.getPassword())).isTrue();
        assertThat(admin.isEnabled()).isTrue();
        assertThat(admin.isEmailVerified()).isTrue();
        assertThat(admin.getEmailVerifiedAt()).isNotNull();
        assertThat(admin.getInstitution()).isNull();

        // Re-running bootstrap does not create a duplicate admin or overwrite password
        String initialHash = admin.getPassword();
        adminBootstrapRunner.run(new DefaultApplicationArguments());
        assertThat(userRepository.count()).isEqualTo(1L);
        assertThat(userRepository.findByEmail("tpo.admin@placetrack.edu").orElseThrow().getPassword())
                .isEqualTo(initialHash);

        // Public ADMIN registration remains blocked
        RegisterRequest regAdmin = new RegisterRequest();
        regAdmin.setFullName("Unauthorized Admin");
        regAdmin.setEmail("rogue@placetrack.edu");
        regAdmin.setPassword("RoguePass@123");
        regAdmin.setRole(UserRole.SUPER_ADMIN);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(regAdmin)))
                .andExpect(status().isForbidden());

        // Bootstrapped SUPER_ADMIN signs in through Admin Portal and accesses admin dashboard
        LoginRequest loginReq = new LoginRequest();
        loginReq.setEmail("TPO.Admin@PlaceTrack.edu");
        loginReq.setPassword("AdminBoot@2026");
        loginReq.setExpectedPortal(com.placement.auth.dto.LoginPortal.ADMIN);

        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.role").value("SUPER_ADMIN"))
                .andExpect(jsonPath("$.data.user.emailVerified").value(true))
                .andReturn();

        JsonNode json = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        String adminToken = json.path("data").path("accessToken").asText();

        mockMvc.perform(get("/api/v1/dashboard/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
