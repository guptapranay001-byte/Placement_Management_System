package com.placement.common;

import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.config.CorsConfig;
import com.placement.config.CorsProperties;
import com.placement.config.SecurityConfig;
import com.placement.security.CustomAccessDeniedHandler;
import com.placement.security.CustomUserDetailsService;
import com.placement.security.JwtAuthenticationEntryPoint;
import com.placement.security.JwtAuthenticationFilter;
import com.placement.security.JwtService;
import com.placement.security.SecurityErrorResponseWriter;
import com.placement.security.UserPrincipal;
import com.placement.student.controller.StudentController;
import com.placement.student.service.StudentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@WebMvcTest(controllers = {
        StudentController.class,
        Pt012ExceptionAndControllerWebMvcTest.MissingParamProbeController.class
})
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class,
        SecurityErrorResponseWriter.class,
        Pt012ExceptionAndControllerWebMvcTest.MissingParamProbeController.class
})
@EnableConfigurationProperties(CorsProperties.class)
class Pt012ExceptionAndControllerWebMvcTest {

    @RestController
    static class MissingParamProbeController {
        @GetMapping("/api/v1/test/pt012-required-param")
        @PreAuthorize("hasRole('SUPER_ADMIN')")
        public String requireParam(@RequestParam String requiredCode) {
            return requiredCode;
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private StudentService studentService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void globalExceptionHandler_mapsMissingParam400_methodNotAllowed405_andUnknownResource404() throws Exception {
        mockAdminAuth();

        mockMvc.perform(get("/api/v1/test/pt012-required-param")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Required request parameter 'requiredCode' is missing"));

        mockMvc.perform(post("/api/v1/students/unprofiled-users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.message").value("HTTP method 'POST' is not supported for this endpoint"));

        mockMvc.perform(get("/api/v1/unknown-pt012-resource")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Requested endpoint was not found"));
    }

    @Test
    void studentController_rejectsOutOfBoundsQueryParametersWithHttp400() throws Exception {
        mockAdminAuth();

        mockMvc.perform(get("/api/v1/students?graduationYear=1999&minCgpa=10.50&maxBacklogs=-1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.validationErrors.graduationYear").exists())
                .andExpect(jsonPath("$.validationErrors.minCgpa").exists())
                .andExpect(jsonPath("$.validationErrors.maxBacklogs").exists());
    }

    private void mockAdminAuth() {
        User user = new User();
        user.setId(1L);
        user.setFullName("Super Admin");
        user.setEmail("superadmin@college.edu");
        user.setPassword("encoded");
        user.setRole(UserRole.SUPER_ADMIN);
        user.setEnabled(true);
        user.setEmailVerified(true);
        UserPrincipal principal = UserPrincipal.from(user);
        when(jwtService.extractUsername("admin-token")).thenReturn("superadmin@college.edu");
        when(customUserDetailsService.loadUserByUsername("superadmin@college.edu")).thenReturn(principal);
        when(jwtService.isTokenValid("admin-token", principal)).thenReturn(true);
    }
}
