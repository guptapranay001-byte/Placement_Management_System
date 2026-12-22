package com.placement.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.RefreshTokenRepository;
import com.placement.auth.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthModuleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User studentUser;
    private User companyUser;
    private User adminUser;

    @BeforeEach
    void setUp() {
        refreshTokenRepository.deleteAll();
        studentUser = saveUser("Portal Student", "portal.student@college.edu", UserRole.STUDENT);
        companyUser = saveUser("Portal Recruiter", "portal.company@acme.com", UserRole.COMPANY);
        adminUser = saveUser("Portal Admin", "portal.admin@college.edu", UserRole.SUPER_ADMIN);
    }

    @Test
    void studentLoginThroughStudentPortal_succeedsAndCreatesRefreshToken() throws Exception {
        LoginRequest req = buildLoginRequest(studentUser.getEmail(), "Password@123", UserRole.STUDENT);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.role").value("STUDENT"));

        assertThat(refreshTokenRepository.count()).isEqualTo(1L);
    }

    @Test
    void companyLoginThroughCompanyPortal_succeedsAndCreatesRefreshToken() throws Exception {
        LoginRequest req = buildLoginRequest(companyUser.getEmail(), "Password@123", UserRole.COMPANY);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.role").value("COMPANY"));

        assertThat(refreshTokenRepository.count()).isEqualTo(1L);
    }

    @Test
    void adminLoginThroughAdminPortal_succeedsAndCreatesRefreshToken() throws Exception {
        LoginRequest req = buildPortalLoginRequest(adminUser.getEmail(), "Password@123", com.placement.auth.dto.LoginPortal.ADMIN);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.role").value("SUPER_ADMIN"));

        assertThat(refreshTokenRepository.count()).isEqualTo(1L);
    }

    @Test
    void branchAdminLoginThroughAdminPortal_succeedsAndRemainsBlockedFromSuperAdminEndpoints() throws Exception {
        User branchAdmin = new User();
        branchAdmin.setFullName("IT Branch Admin");
        branchAdmin.setEmail("branch.it@jecrc.ac.in");
        branchAdmin.setPassword(passwordEncoder.encode("Password@123"));
        branchAdmin.setRole(UserRole.BRANCH_ADMIN);
        branchAdmin.setInstitution(com.placement.auth.entity.Institution.JECRC_FOUNDATION);
        branchAdmin.setBranch(com.placement.auth.entity.DepartmentBranch.IT);
        branchAdmin.setEnabled(true);
        branchAdmin.setEmailVerified(true);
        userRepository.save(branchAdmin);

        LoginRequest req = buildPortalLoginRequest(branchAdmin.getEmail(), "Password@123", com.placement.auth.dto.LoginPortal.ADMIN);

        var loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.role").value("BRANCH_ADMIN"))
                .andExpect(jsonPath("$.data.user.branch").value("IT"))
                .andReturn();

        String branchAdminToken = objectMapper.readTree(loginResult.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();

        // BRANCH_ADMIN can access personal auth/me and personal notifications
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/auth/me")
                        .header(org.springframework.http.HttpHeaders.AUTHORIZATION, "Bearer " + branchAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("BRANCH_ADMIN"))
                .andExpect(jsonPath("$.data.branch").value("IT"));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/notifications")
                        .header(org.springframework.http.HttpHeaders.AUTHORIZATION, "Bearer " + branchAdminToken))
                .andExpect(status().isOk());

        // Remaining un-scoped SUPER_ADMIN endpoints still reject BRANCH_ADMIN with 403
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/dashboard/admin")
                        .header(org.springframework.http.HttpHeaders.AUTHORIZATION, "Bearer " + branchAdminToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/companies")
                        .header(org.springframework.http.HttpHeaders.AUTHORIZATION, "Bearer " + branchAdminToken))
                .andExpect(status().isForbidden());

        // Phase 3B: BRANCH_ADMIN can access own scoped student listing, while cross-branch query rejects with 403
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/students")
                        .header(org.springframework.http.HttpHeaders.AUTHORIZATION, "Bearer " + branchAdminToken))
                .andExpect(status().isOk());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/students")
                        .param("branch", "CSE")
                        .header(org.springframework.http.HttpHeaders.AUTHORIZATION, "Bearer " + branchAdminToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentAttemptingAdminPortal_returns403AndCreatesNoRefreshToken() throws Exception {
        LoginRequest req = buildPortalLoginRequest(studentUser.getEmail(), "Password@123", com.placement.auth.dto.LoginPortal.ADMIN);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.data").doesNotExist());

        assertThat(refreshTokenRepository.count()).isZero();
    }

    @Test
    void companyAttemptingStudentPortal_returns403AndCreatesNoRefreshToken() throws Exception {
        LoginRequest req = buildLoginRequest(companyUser.getEmail(), "Password@123", UserRole.STUDENT);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(403));

        assertThat(refreshTokenRepository.count()).isZero();
    }

    @Test
    void adminAttemptingCompanyPortal_returns403AndCreatesNoRefreshToken() throws Exception {
        LoginRequest req = buildLoginRequest(adminUser.getEmail(), "Password@123", UserRole.COMPANY);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(403));

        assertThat(refreshTokenRepository.count()).isZero();
    }

    @Test
    void loginWithoutExpectedRole_remainsBackwardCompatible() throws Exception {
        LoginRequest req = buildLoginRequest(studentUser.getEmail(), "Password@123", null);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.data.user.role").value("STUDENT"));

        assertThat(refreshTokenRepository.count()).isEqualTo(1L);
    }

    @Test
    void publicAdminRegistration_remainsBlockedWith403() throws Exception {
        for (UserRole adminRole : new UserRole[]{UserRole.SUPER_ADMIN, UserRole.BRANCH_ADMIN}) {
            RegisterRequest req = new RegisterRequest();
            req.setFullName("Blocked Admin");
            req.setEmail("blocked." + adminRole.name().toLowerCase() + "@college.edu");
            req.setPassword("Password@123");
            req.setRole(adminRole);

            mockMvc.perform(post("/api/v1/auth/register")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.success").value(false))
                    .andExpect(jsonPath("$.status").value(403));

            assertThat(userRepository.findByEmail(req.getEmail())).isEmpty();
        }
        assertThat(refreshTokenRepository.count()).isZero();
    }

    @Test
    void logoutAll_revokesAllActiveRefreshTokensForUserAcrossSessionsOnly() throws Exception {
        // Login twice for studentUser (two devices) + once for companyUser
        var studentSession1 = loginAndReadData(studentUser.getEmail(), UserRole.STUDENT);
        String studentAccess1 = studentSession1.path("accessToken").asText();
        String studentRefresh1 = studentSession1.path("refreshToken").asText();
        String studentRefresh2 = loginAndReadData(studentUser.getEmail(), UserRole.STUDENT).path("refreshToken").asText();
        String companyRefresh = loginAndReadData(companyUser.getEmail(), UserRole.COMPANY).path("refreshToken").asText();

        assertThat(refreshTokenRepository.count()).isEqualTo(3L);

        mockMvc.perform(post("/api/v1/auth/logout-all")
                        .header(org.springframework.http.HttpHeaders.AUTHORIZATION, "Bearer " + studentAccess1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // Both student device refresh tokens are rejected with 401
        for (String revokedRefresh : new String[]{studentRefresh1, studentRefresh2}) {
            com.placement.auth.dto.RefreshTokenRequest refreshReq = new com.placement.auth.dto.RefreshTokenRequest();
            refreshReq.setRefreshToken(revokedRefresh);
            mockMvc.perform(post("/api/v1/auth/refresh")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(refreshReq)))
                    .andExpect(status().isUnauthorized());
        }

        // Other user's refresh token remains active and rotates cleanly
        com.placement.auth.dto.RefreshTokenRequest companyRefreshReq = new com.placement.auth.dto.RefreshTokenRequest();
        companyRefreshReq.setRefreshToken(companyRefresh);
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(companyRefreshReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
    }

    private com.fasterxml.jackson.databind.JsonNode loginAndReadData(String email, UserRole role) throws Exception {
        LoginRequest req = buildLoginRequest(email, "Password@123", role);
        var res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private User saveUser(String fullName, String email, UserRole role) {
        User u = new User();
        u.setFullName(fullName);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode("Password@123"));
        u.setRole(role);
        u.setEnabled(true);
        return userRepository.save(u);
    }

    private LoginRequest buildLoginRequest(String email, String password, UserRole expectedRole) {
        LoginRequest req = new LoginRequest();
        req.setEmail(email);
        req.setPassword(password);
        req.setExpectedRole(expectedRole);
        return req;
    }

    private LoginRequest buildPortalLoginRequest(
            String email,
            String password,
            com.placement.auth.dto.LoginPortal expectedPortal
    ) {
        LoginRequest req = new LoginRequest();
        req.setEmail(email);
        req.setPassword(password);
        req.setExpectedPortal(expectedPortal);
        return req;
    }
}
