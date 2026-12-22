package com.placement.offer.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.response.PagedResponse;
import com.placement.config.CorsConfig;
import com.placement.config.CorsProperties;
import com.placement.config.SecurityConfig;
import com.placement.offer.dto.*;
import com.placement.offer.entity.OfferStatus;
import com.placement.offer.service.OfferService;
import com.placement.placement.entity.EmploymentType;
import com.placement.security.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@WebMvcTest(controllers = OfferController.class)
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        CustomAccessDeniedHandler.class,
        SecurityErrorResponseWriter.class
})
@EnableConfigurationProperties(CorsProperties.class)
class OfferControllerWebMvcTest {

    private static final byte[] PDF_BYTES = "%PDF-1.4\n%%EOF".getBytes(StandardCharsets.UTF_8);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private OfferService offerService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void offerEndpoints_requireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/offers/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void adminEndpoints_enforceAdminRole() throws Exception {
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");
        mockBearerAuth(2L, "branch.cse@jecrc.ac.in", UserRole.BRANCH_ADMIN, "branch-token");
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(20L, "hr@company.com", UserRole.COMPANY, "company-token");

        OfferResponse draft = OfferResponse.builder().id(10L).status(OfferStatus.DRAFT).build();
        when(offerService.createOfferByAdmin(eq(1L), any())).thenReturn(draft);
        when(offerService.listOffersForAdmin(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of())));
        when(offerService.getOfferForAdmin(any(), eq(10L))).thenReturn(draft);
        when(offerService.updateDraftOfferByAdmin(eq(1L), eq(10L), any())).thenReturn(draft);
        when(offerService.releaseOfferByAdmin(eq(1L), eq(10L))).thenReturn(OfferResponse.builder().id(10L).status(OfferStatus.PENDING).build());
        when(offerService.withdrawOfferByAdmin(eq(1L), eq(10L), any())).thenReturn(OfferResponse.builder().id(10L).status(OfferStatus.WITHDRAWN).build());

        mockMvc.perform(post("/api/v1/offers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateRequest())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(10));

        mockMvc.perform(get("/api/v1/offers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/offers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/offers/10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/offers/10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/offers/10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateRequest())))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/offers/10/release")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        mockMvc.perform(patch("/api/v1/offers/10/withdraw")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WITHDRAWN"));

        mockMvc.perform(delete("/api/v1/offers/10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/offers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateRequest())))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/offers/10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateRequest())))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/offers/10/release")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/offers/10/withdraw")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/offers/10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/offers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateRequest())))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/offers")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateRequest())))
                .andExpect(status().isForbidden());
    }

    @Test
    void companyEndpoints_enforceCompanyRoleAndUploadDownload() throws Exception {
        mockBearerAuth(1L, "admin@college.edu", UserRole.SUPER_ADMIN, "admin-token");
        mockBearerAuth(2L, "branch@jecrc.ac.in", UserRole.BRANCH_ADMIN, "branch-token");
        mockBearerAuth(20L, "hr@company.com", UserRole.COMPANY, "company-token");
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");

        OfferResponse offer = OfferResponse.builder().id(11L).status(OfferStatus.DRAFT).offerLetterAvailable(true).build();
        when(offerService.createOfferByCompany(eq(20L), any())).thenReturn(offer);
        when(offerService.listOffersForCompany(eq(20L), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of())));
        when(offerService.getOfferForCompany(20L, 11L)).thenReturn(offer);
        when(offerService.getOfferForCompany(20L, 99L)).thenThrow(new ForbiddenOperationException("Not owner"));
        when(offerService.uploadOfferLetterByCompany(eq(20L), eq(11L), any())).thenReturn(offer);
        doThrow(new ForbiddenOperationException("Not owner")).when(offerService).deleteDraftOfferByCompany(20L, 99L);
        doThrow(new com.placement.common.exception.BadRequestException("Only DRAFT offers can be deleted"))
                .when(offerService).deleteDraftOfferByCompany(20L, 12L);

        mockMvc.perform(post("/api/v1/offers/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(buildCreateRequest())))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/offers/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/offers/company/11")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/offers/company/99")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isForbidden());

        MockMultipartFile letter = new MockMultipartFile("file", "offer.pdf", MediaType.APPLICATION_PDF_VALUE, PDF_BYTES);
        mockMvc.perform(multipart("/api/v1/offers/company/11/letter")
                        .file(letter)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/v1/offers/company/11")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        verify(offerService).deleteDraftOfferByCompany(20L, 11L);

        mockMvc.perform(delete("/api/v1/offers/company/99")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/offers/company/12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/offers/company")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/offers/company/11")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/offers/company/11")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/offers/company/11")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer branch-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentEndpoints_enforceStudentRoleAndDownloadHeaders() throws Exception {
        mockBearerAuth(10L, "student@college.edu", UserRole.STUDENT, "student-token");
        mockBearerAuth(20L, "hr@company.com", UserRole.COMPANY, "company-token");

        when(offerService.listMyOffers(eq(10L), any(), any()))
                .thenReturn(PagedResponse.from(new PageImpl<>(List.of(
                        OfferSummaryResponse.builder().id(12L).status(OfferStatus.PENDING).build()
                ))));
        when(offerService.getMyOffer(10L, 12L))
                .thenReturn(OfferResponse.builder().id(12L).status(OfferStatus.PENDING).build());
        when(offerService.acceptOffer(eq(10L), eq(12L), any()))
                .thenReturn(OfferResponse.builder().id(12L).status(OfferStatus.ACCEPTED).build());
        when(offerService.rejectOffer(eq(10L), eq(12L), any()))
                .thenReturn(OfferResponse.builder().id(12L).status(OfferStatus.REJECTED).build());
        when(offerService.downloadMyOfferLetter(10L, 12L))
                .thenReturn(new OfferLetterDownloadPayload(new ByteArrayResource(PDF_BYTES), "Offer_Letter.pdf", "application/pdf", PDF_BYTES.length));

        mockMvc.perform(get("/api/v1/offers/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].id").value(12));

        mockMvc.perform(get("/api/v1/offers/me/12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/offers/me/12/accept")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACCEPTED"));

        mockMvc.perform(patch("/api/v1/offers/me/12/reject")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));

        mockMvc.perform(get("/api/v1/offers/me/12/letter")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer student-token"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.containsString("Offer_Letter.pdf")))
                .andExpect(content().bytes(PDF_BYTES));

        mockMvc.perform(get("/api/v1/offers/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer company-token"))
                .andExpect(status().isForbidden());
    }

    private void mockBearerAuth(Long userId, String email, UserRole role, String token) {
        User user = new User();
        user.setId(userId);
        user.setFullName(role.name() + " User");
        user.setEmail(email);
        user.setPassword("hashed");
        user.setRole(role);
        user.setEnabled(true);
        UserPrincipal principal = UserPrincipal.from(user);

        when(jwtService.extractUsername(token)).thenReturn(email);
        when(customUserDetailsService.loadUserByUsername(email)).thenReturn(principal);
        when(jwtService.isTokenValid(token, principal)).thenReturn(true);
    }

    private CreateOfferRequest buildCreateRequest() {
        CreateOfferRequest req = new CreateOfferRequest();
        req.setApplicationId(5L);
        req.setJobTitle("Backend Engineer");
        req.setEmploymentType(EmploymentType.FULL_TIME);
        req.setWorkLocation("Bengaluru");
        req.setCtcLpa(new BigDecimal("18.00"));
        req.setOfferExpiryDate(LocalDateTime.now().plusDays(10));
        req.setExpectedJoiningDate(LocalDate.now().plusDays(30));
        return req;
    }
}
