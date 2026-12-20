package com.placement.admin.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.admin.dto.*;
import com.placement.admin.service.AdminUserService;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.response.PagedResponse;
import com.placement.config.CorsConfig;
import com.placement.config.CorsProperties;
import com.placement.config.SecurityConfig;
import com.placement.security.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mapping.PropertyReferenceException;
import org.springframework.data.util.TypeInformation;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@WebMvcTest(controllers = AdminUserController.class)
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class,
        SecurityErrorResponseWriter.class
})
@EnableConfigurationProperties(CorsProperties.class)
class AdminUserControllerWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AdminUserService adminUserService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void adminUsersEndpoints_requireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/admin/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void nonSuperAdminRoles_areForbiddenFromAllAdminUserEndpoints() throws Exception {
        mockBearerAuth(2L, "branch.it@jecrc.ac.in", UserRole.BRANCH_ADMIN, DepartmentBranch.IT, "branch-token");
        mockBearerAuth(3L, "student.it27@jecrc.ac.in", UserRole.STUDENT, DepartmentBranch.IT, "student-token");
        mockBearerAuth(4L, "hr@acme.com", UserRole.COMPANY, null, "company-token");

        for (String token : new String[]{"branch-token", "student-token", "company-token"}) {
            mockMvc.perform(get("/api/v1/admin/users")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isForbidden());

            mockMvc.perform(post("/api/v1/admin/users/branch-admins")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"fullName\":\"Dr. Blocked\",\"email\":\"x@jecrc.ac.in\",\"password\":\"StrongPass@123\",\"branch\":\"IT\"}"))
                    .andExpect(status().isForbidden());

            mockMvc.perform(patch("/api/v1/admin/users/10/branch")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"branch\":\"CSE\"}"))
                    .andExpect(status().isForbidden());

            mockMvc.perform(patch("/api/v1/admin/users/10/status")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"enabled\":false}"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void superAdminEndpoints_validatePayloadsAndNeverExposePasswords() throws Exception {
        mockBearerAuth(1L, "super@jecrc.ac.in", UserRole.SUPER_ADMIN, null, "super-token");

        // Invalid DTO fails with 400 validationErrors
        CreateBranchAdminRequest badReq = new CreateBranchAdminRequest();
        badReq.setFullName("");
        badReq.setEmail("bad");
        badReq.setPassword("123");

        mockMvc.perform(post("/api/v1/admin/users/branch-admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer super-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(badReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.fullName").exists())
                .andExpect(jsonPath("$.validationErrors.email").exists())
                .andExpect(jsonPath("$.validationErrors.password").exists())
                .andExpect(jsonPath("$.validationErrors.branch").exists());

        // Unsupported branch enum returns 400
        mockMvc.perform(post("/api/v1/admin/users/branch-admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer super-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Dr. A\",\"email\":\"a@jecrc.ac.in\",\"password\":\"StrongPass@123\",\"branch\":\"BIOTECH\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/admin/users/branch-admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer super-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Dr. B\",\"email\":\"b@jecrc.ac.in\",\"password\":\"StrongPass@123\",\"branch\":\"AI\"}"))
                .andExpect(status().isBadRequest());

        AdminUserResponse sample = AdminUserResponse.builder()
                .id(15L)
                .fullName("Dr. Meera Nair")
                .email("meera.it@jecrc.ac.in")
                .role(UserRole.BRANCH_ADMIN)
                .institution(Institution.JECRC_FOUNDATION)
                .branch(DepartmentBranch.IT)
                .enabled(true)
                .emailVerified(true)
                .build();

        when(adminUserService.createBranchAdmin(eq(1L), any(CreateBranchAdminRequest.class))).thenReturn(sample);
        when(adminUserService.listAdminUsers(eq(1L), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of(sample))));

        CreateBranchAdminRequest validReq = new CreateBranchAdminRequest();
        validReq.setFullName("Dr. Meera Nair");
        validReq.setEmail("meera.it@jecrc.ac.in");
        validReq.setPassword("StrongPass@123");
        validReq.setBranch(DepartmentBranch.IT);

        mockMvc.perform(post("/api/v1/admin/users/branch-admins")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer super-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("BRANCH_ADMIN"))
                .andExpect(jsonPath("$.data.institution").value("JECRC_FOUNDATION"))
                .andExpect(jsonPath("$.data.branch").value("IT"))
                .andExpect(jsonPath("$.data.password").doesNotExist());

        mockMvc.perform(get("/api/v1/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer super-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].email").value("meera.it@jecrc.ac.in"))
                .andExpect(jsonPath("$.data.content[0].password").doesNotExist());
    }

    @Test
    void listAdminUsers_passesCreatedAtDescSort_andMapsPropertyReferenceExceptionToBadRequest() throws Exception {
        mockBearerAuth(1L, "super@jecrc.ac.in", UserRole.SUPER_ADMIN, null, "super-token");

        AdminUserResponse sample = AdminUserResponse.builder()
                .id(15L)
                .fullName("Dr. Meera Nair")
                .email("meera.it@jecrc.ac.in")
                .role(UserRole.BRANCH_ADMIN)
                .institution(Institution.JECRC_FOUNDATION)
                .branch(DepartmentBranch.IT)
                .enabled(true)
                .emailVerified(true)
                .build();

        when(adminUserService.listAdminUsers(eq(1L), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of(sample))));

        mockMvc.perform(get("/api/v1/admin/users")
                        .param("page", "0")
                        .param("size", "5")
                        .param("sort", "createdAt,desc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer super-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].email").value("meera.it@jecrc.ac.in"));

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(adminUserService).listAdminUsers(eq(1L), any(), any(), any(), any(), pageableCaptor.capture());
        Sort.Order order = pageableCaptor.getValue().getSort().getOrderFor("createdAt");
        assertThat(order).isNotNull();
        assertThat(order.getDirection()).isEqualTo(Sort.Direction.DESC);

        when(adminUserService.listAdminUsers(eq(1L), any(), any(), any(), any(), any()))
                .thenThrow(new PropertyReferenceException("[\"string\"]", TypeInformation.of(User.class), List.of()));

        mockMvc.perform(get("/api/v1/admin/users")
                        .param("page", "0")
                        .param("size", "1")
                        .param("sort", "[\"string\"]")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer super-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid sort property '[\"string\"]'"));
    }

    private void mockBearerAuth(
            Long userId,
            String email,
            UserRole role,
            DepartmentBranch branch,
            String token
    ) {
        User user = new User();
        user.setId(userId);
        user.setFullName("User " + role.name());
        user.setEmail(email);
        user.setPassword("encoded");
        user.setRole(role);
        user.setBranch(branch);
        user.setEnabled(true);
        user.setEmailVerified(true);

        UserPrincipal principal = UserPrincipal.from(user);
        when(jwtService.extractUsername(token)).thenReturn(email);
        when(customUserDetailsService.loadUserByUsername(email)).thenReturn(principal);
        when(jwtService.isTokenValid(token, principal)).thenReturn(true);
    }
}
