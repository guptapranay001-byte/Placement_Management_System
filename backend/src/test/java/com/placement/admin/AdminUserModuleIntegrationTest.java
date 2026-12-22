package com.placement.admin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.admin.dto.*;
import com.placement.admin.service.AdminUserService;
import com.placement.application.repository.ApplicationRepository;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.auth.dto.LoginPortal;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RefreshTokenRequest;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.EmailVerificationOtpRepository;
import com.placement.auth.repository.RefreshTokenRepository;
import com.placement.auth.repository.UserRepository;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.company.repository.CompanyRepository;
import com.placement.interview.repository.InterviewRepository;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.offer.repository.OfferRepository;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.resume.repository.ResumeRepository;
import com.placement.security.AdminScopeResolver;
import com.placement.student.repository.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class AdminUserModuleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private AdminScopeResolver adminScopeResolver;
    @Autowired
    private AdminUserService adminUserService;

    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private NotificationAnnouncementRepository announcementRepository;
    @Autowired
    private AttendanceRepository attendanceRepository;
    @Autowired
    private OfferRepository offerRepository;
    @Autowired
    private InterviewRepository interviewRepository;
    @Autowired
    private ApplicationRepository applicationRepository;
    @Autowired
    private ResumeRepository resumeRepository;
    @Autowired
    private PlacementDriveRepository driveRepository;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private StudentRepository studentRepository;
    @Autowired
    private RefreshTokenRepository refreshTokenRepository;
    @Autowired
    private EmailVerificationOtpRepository otpRepository;
    @Autowired
    private UserRepository userRepository;

    private User superAdmin;

    @BeforeEach
    void cleanAndSeedSuperAdmin() {
        notificationRepository.deleteAllInBatch();
        announcementRepository.deleteAllInBatch();
        attendanceRepository.deleteAllInBatch();
        offerRepository.deleteAllInBatch();
        interviewRepository.deleteAllInBatch();
        applicationRepository.deleteAllInBatch();
        resumeRepository.deleteAllInBatch();
        driveRepository.deleteAllInBatch();
        companyRepository.deleteAllInBatch();
        studentRepository.deleteAllInBatch();
        refreshTokenRepository.deleteAllInBatch();
        otpRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();

        superAdmin = saveUser("Chief Placement Officer", "tpo@jecrc.ac.in", UserRole.SUPER_ADMIN, null, null, true);
    }

    @Test
    void superAdminLifecycle_managesBranchAdminsEnforcesSecurityAndRevokesSessions() throws Exception {
        String superToken = loginAndGetAccessToken("tpo@jecrc.ac.in", "Password@123");

        // 1. Create two BRANCH_ADMIN accounts; invalid/missing branches and role escalation rejected
        CreateBranchAdminRequest createIt = new CreateBranchAdminRequest();
        createIt.setFullName("  Dr. Meera Nair  ");
        createIt.setEmail("Meera.IT@JECRC.AC.IN");
        createIt.setPassword("BranchPass@123");
        createIt.setBranch(DepartmentBranch.IT);
        createIt.setInstitution("SPOOFED_INSTITUTION");

        MvcResult createdItRes = mockMvc.perform(post("/api/v1/admin/users/branch-admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createIt)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.email").value("meera.it@jecrc.ac.in"))
                .andExpect(jsonPath("$.data.role").value("BRANCH_ADMIN"))
                .andExpect(jsonPath("$.data.institution").value("JECRC_FOUNDATION"))
                .andExpect(jsonPath("$.data.branch").value("IT"))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andReturn();

        long itAdminId = objectMapper.readTree(createdItRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/admin/users/branch-admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Missing Branch\",\"email\":\"missing.b@jecrc.ac.in\",\"password\":\"BranchPass@123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.branch").exists());

        mockMvc.perform(post("/api/v1/admin/users/branch-admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Invalid Branch\",\"email\":\"bad.b@jecrc.ac.in\",\"password\":\"BranchPass@123\",\"branch\":\"MECH\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/admin/users/branch-admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Deprecated AI\",\"email\":\"old.ai@jecrc.ac.in\",\"password\":\"BranchPass@123\",\"branch\":\"AI\"}"))
                .andExpect(status().isBadRequest());

        CreateBranchAdminRequest postEscalate = new CreateBranchAdminRequest();
        postEscalate.setFullName("Post Escalate");
        postEscalate.setEmail("post.esc@jecrc.ac.in");
        postEscalate.setPassword("BranchPass@123");
        postEscalate.setBranch(DepartmentBranch.IT);
        postEscalate.setRole(UserRole.SUPER_ADMIN);
        mockMvc.perform(post("/api/v1/admin/users/branch-admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(postEscalate)))
                .andExpect(status().isForbidden());

        CreateBranchAdminRequest createAids = new CreateBranchAdminRequest();
        createAids.setFullName("TPO AIDS");
        createAids.setEmail("tpo.aids@jecrc.ac.in");
        createAids.setPassword("BranchPass@123");
        createAids.setBranch(DepartmentBranch.AIDS);
        mockMvc.perform(post("/api/v1/admin/users/branch-admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createAids)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.branch").value("AIDS"));

        CreateBranchAdminRequest createCse = new CreateBranchAdminRequest();
        createCse.setFullName("Prof. Alok Sharma");
        createCse.setEmail("alok.cse@jecrc.ac.in");
        createCse.setPassword("BranchPass@123");
        createCse.setBranch(DepartmentBranch.CSE);
        mockMvc.perform(post("/api/v1/admin/users/branch-admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createCse)))
                .andExpect(status().isCreated());

        // Duplicate normalized email rejected (409)
        mockMvc.perform(post("/api/v1/admin/users/branch-admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createIt)))
                .andExpect(status().isConflict());

        // 2. Role escalation via PUT rejected (403) and valid PUT updates cleanly without exposing password
        UpdateBranchAdminRequest escalationReq = new UpdateBranchAdminRequest();
        escalationReq.setFullName("Meera Nair");
        escalationReq.setEmail("meera.it@jecrc.ac.in");
        escalationReq.setBranch(DepartmentBranch.IT);
        escalationReq.setRole(UserRole.SUPER_ADMIN);
        mockMvc.perform(put("/api/v1/admin/users/{id}", itAdminId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(escalationReq)))
                .andExpect(status().isForbidden());

        UpdateBranchAdminRequest validUpdate = new UpdateBranchAdminRequest();
        validUpdate.setFullName("Dr. Meera Nair Updated");
        validUpdate.setEmail("meera.updated@jecrc.ac.in");
        validUpdate.setBranch(DepartmentBranch.CSAI);
        validUpdate.setInstitution("OTHER_INST");
        mockMvc.perform(put("/api/v1/admin/users/{id}", itAdminId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validUpdate)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Dr. Meera Nair Updated"))
                .andExpect(jsonPath("$.data.email").value("meera.updated@jecrc.ac.in"))
                .andExpect(jsonPath("$.data.branch").value("CSAI"))
                .andExpect(jsonPath("$.data.institution").value("JECRC_FOUNDATION"))
                .andExpect(jsonPath("$.data.role").value("BRANCH_ADMIN"))
                .andExpect(jsonPath("$.data.password").doesNotExist());

        UpdateBranchAdminRequest restoreEmail = new UpdateBranchAdminRequest();
        restoreEmail.setFullName("Dr. Meera Nair");
        restoreEmail.setEmail("meera.it@jecrc.ac.in");
        restoreEmail.setBranch(DepartmentBranch.IT);
        mockMvc.perform(put("/api/v1/admin/users/{id}", itAdminId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(restoreEmail)))
                .andExpect(status().isOk());

        // 3. List & filter with pagination and single-get (never exposes password)
        mockMvc.perform(get("/api/v1/admin/users")
                        .param("role", "BRANCH_ADMIN")
                        .param("branch", "it")
                        .param("enabled", "true")
                        .param("search", "meera")
                        .param("page", "0")
                        .param("size", "5")
                        .param("sort", "createdAt,desc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].email").value("meera.it@jecrc.ac.in"))
                .andExpect(jsonPath("$.data.content[0].password").doesNotExist());

        // Valid sort across multiple admins returns 200 OK; invalid or disallowed sort fields return 400 Bad Request
        mockMvc.perform(get("/api/v1/admin/users")
                        .param("page", "0")
                        .param("size", "10")
                        .param("sort", "createdAt,desc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(4));

        // Reassigning an admin to AIDS updates branch cleanly
        UpdateBranchAdminBranchRequest toAids = new UpdateBranchAdminBranchRequest();
        toAids.setBranch(DepartmentBranch.AIDS);
        mockMvc.perform(patch("/api/v1/admin/users/{id}/branch", itAdminId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(toAids)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.branch").value("AIDS"));

        UpdateBranchAdminBranchRequest backToIt = new UpdateBranchAdminBranchRequest();
        backToIt.setBranch(DepartmentBranch.IT);
        mockMvc.perform(patch("/api/v1/admin/users/{id}/branch", itAdminId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(backToIt)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.branch").value("IT"));

        mockMvc.perform(get("/api/v1/admin/users")
                        .param("page", "0")
                        .param("size", "1")
                        .param("sort", "[\"string\"]")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/v1/admin/users")
                        .param("page", "0")
                        .param("size", "5")
                        .param("sort", "password,asc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(get("/api/v1/admin/users/{id}", itAdminId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("meera.it@jecrc.ac.in"))
                .andExpect(jsonPath("$.data.password").doesNotExist());

        // 4. Newly created BRANCH_ADMIN logs in via ADMIN portal
        JsonNode branchTokens = loginFull("meera.it@jecrc.ac.in", "BranchPass@123");
        String branchAccessToken = branchTokens.path("accessToken").asText();
        String branchRefreshToken = branchTokens.path("refreshToken").asText();

        // BRANCH_ADMIN, STUDENT, and COMPANY receive 403 on /api/v1/admin/users/**
        mockMvc.perform(get("/api/v1/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + branchAccessToken))
                .andExpect(status().isForbidden());

        User student = saveUser("Student", "s.it27@jecrc.ac.in", UserRole.STUDENT, Institution.JECRC_FOUNDATION, DepartmentBranch.IT, true);
        User company = saveUser("Acme HR", "hr@acme.com", UserRole.COMPANY, null, null, true);
        String studentToken = loginAndGetAccessToken(student.getEmail(), "Password@123");
        String companyToken = loginAndGetAccessToken(company.getEmail(), "Password@123");

        mockMvc.perform(get("/api/v1/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + companyToken))
                .andExpect(status().isForbidden());

        // 5. Branch reassignment revokes refresh tokens AND DB scope updates immediately
        UpdateBranchAdminBranchRequest reassign = new UpdateBranchAdminBranchRequest();
        reassign.setBranch(DepartmentBranch.ECE);
        mockMvc.perform(patch("/api/v1/admin/users/{id}/branch", itAdminId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reassign)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.branch").value("ECE"));

        assertThat(adminScopeResolver.resolveForUser(itAdminId).assignedBranch())
                .isEqualTo(DepartmentBranch.ECE);

        RefreshTokenRequest staleRefresh = new RefreshTokenRequest();
        staleRefresh.setRefreshToken(branchRefreshToken);
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(staleRefresh)))
                .andExpect(status().isUnauthorized());

        // Obtain fresh session, then disable BRANCH_ADMIN and verify immediate lockout
        JsonNode refreshedSession = loginFull("meera.it@jecrc.ac.in", "BranchPass@123");
        String activeAccessBeforeDisable = refreshedSession.path("accessToken").asText();
        String activeRefreshBeforeDisable = refreshedSession.path("refreshToken").asText();

        UpdateAdminStatusRequest disableReq = new UpdateAdminStatusRequest();
        disableReq.setEnabled(false);
        mockMvc.perform(patch("/api/v1/admin/users/{id}/status", itAdminId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(disableReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));

        // Existing access token rejected (401), refresh token rejected (401), login rejected (403), scope fails closed (403)
        mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + activeAccessBeforeDisable))
                .andExpect(status().isUnauthorized());

        RefreshTokenRequest disabledRefresh = new RefreshTokenRequest();
        disabledRefresh.setRefreshToken(activeRefreshBeforeDisable);
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(disabledRefresh)))
                .andExpect(status().isUnauthorized());

        LoginRequest disabledLogin = new LoginRequest();
        disabledLogin.setEmail("meera.it@jecrc.ac.in");
        disabledLogin.setPassword("BranchPass@123");
        disabledLogin.setExpectedPortal(LoginPortal.ADMIN);
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(disabledLogin)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));

        assertThatThrownBy(() -> adminScopeResolver.resolveForUser(itAdminId))
                .isInstanceOf(ForbiddenOperationException.class);

        // 6. Self-disable blocked & last enabled SUPER_ADMIN protected
        mockMvc.perform(patch("/api/v1/admin/users/{id}/status", superAdmin.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(disableReq)))
                .andExpect(status().isForbidden());

        User secondSuper = saveUser("Deputy Super", "deputy@jecrc.ac.in", UserRole.SUPER_ADMIN, null, null, true);
        mockMvc.perform(patch("/api/v1/admin/users/{id}/status", secondSuper.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(disableReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));

        assertThat(userRepository.countByRoleAndEnabledTrueAndIdNot(UserRole.SUPER_ADMIN, superAdmin.getId())).isZero();
        UpdateAdminStatusRequest disableLast = new UpdateAdminStatusRequest();
        disableLast.setEnabled(false);
        assertThatThrownBy(() -> adminUserService.updateStatus(superAdmin.getId(), superAdmin.getId(), disableLast))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    private String loginAndGetAccessToken(String email, String password) throws Exception {
        return loginFull(email, password).path("accessToken").asText();
    }

    private JsonNode loginFull(String email, String password) throws Exception {
        LoginRequest req = new LoginRequest();
        req.setEmail(email);
        req.setPassword(password);
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private User saveUser(
            String fullName,
            String email,
            UserRole role,
            Institution institution,
            DepartmentBranch branch,
            boolean enabled
    ) {
        User u = new User();
        u.setFullName(fullName);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode("Password@123"));
        u.setRole(role);
        u.setInstitution(institution);
        u.setBranch(branch);
        u.setEnabled(enabled);
        u.setEmailVerified(true);
        return userRepository.save(u);
    }
}
