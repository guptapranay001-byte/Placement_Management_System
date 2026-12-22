package com.placement.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies PT-019 OpenAPI / Swagger standardization across all backend controllers:
 * expanded Pageable query params, accurate public vs bearerAuth security metadata,
 * standardized @ApiResponses coverage, and application/pdf media types for binary downloads.
 */
@ActiveProfiles("test")
@AutoConfigureMockMvc
@SpringBootTest(properties = {
        "springdoc.api-docs.enabled=true",
        "springdoc.swagger-ui.enabled=false"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class Pt019OpenApiStandardizationTest {

    private static final Set<String> PUBLIC_OPERATIONS = Set.of(
            "GET /api/v1/health",
            "POST /api/v1/auth/register",
            "POST /api/v1/auth/verify-email",
            "POST /api/v1/auth/resend-otp",
            "POST /api/v1/auth/login",
            "POST /api/v1/auth/refresh",
            "POST /api/v1/auth/logout",
            "GET /api/v1/auth/oauth2/google/authorize",
            "GET /api/v1/auth/oauth2/google/callback",
            "POST /api/v1/auth/oauth2/exchange"
    );

    private static final List<String> PAGINATED_ENDPOINTS = List.of(
            "/api/v1/admin/users",
            "/api/v1/students",
            "/api/v1/students/unprofiled-users",
            "/api/v1/companies",
            "/api/v1/companies/unprofiled-users",
            "/api/v1/drives",
            "/api/v1/drives/open",
            "/api/v1/applications/me",
            "/api/v1/applications/admin",
            "/api/v1/applications/admin/drives/{driveId}",
            "/api/v1/applications/company",
            "/api/v1/applications/company/drives/{driveId}",
            "/api/v1/interviews",
            "/api/v1/interviews/company",
            "/api/v1/interviews/me",
            "/api/v1/offers",
            "/api/v1/offers/company",
            "/api/v1/offers/me",
            "/api/v1/attendance",
            "/api/v1/attendance/drives/{driveId}",
            "/api/v1/attendance/me",
            "/api/v1/notifications",
            "/api/v1/notifications/admin",
            "/api/v1/notifications/admin/announcements",
            "/api/v1/analytics/companies"
    );

    private static final List<String> PDF_DOWNLOAD_ENDPOINTS = List.of(
            "/api/v1/resumes/me/download",
            "/api/v1/resumes/me/versions/{versionId}/download",
            "/api/v1/resumes/students/{studentId}/download",
            "/api/v1/resumes/students/{studentId}/versions/{versionId}/download",
            "/api/v1/offers/{offerId}/letter",
            "/api/v1/offers/company/{offerId}/letter",
            "/api/v1/offers/me/{offerId}/letter"
    );

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private JsonNode openApi;

    @BeforeAll
    void loadOpenApiSpec() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();
        openApi = objectMapper.readTree(result.getResponse().getContentAsString());
    }

    @Test
    void publicAndAuthenticatedOperations_exposeAccurateSecurityMetadata() {
        JsonNode bearerScheme = openApi.path("components").path("securitySchemes").path("bearerAuth");
        assertThat(bearerScheme.path("type").asText()).isEqualTo("http");
        assertThat(bearerScheme.path("scheme").asText()).isEqualTo("bearer");

        JsonNode paths = openApi.path("paths");
        assertThat(paths.isObject()).isTrue();

        List<String> seenPublicOps = new ArrayList<>();
        for (Map.Entry<String, JsonNode> pathEntry : paths.properties()) {
            String path = pathEntry.getKey();
            for (Map.Entry<String, JsonNode> methodEntry : pathEntry.getValue().properties()) {
                String method = methodEntry.getKey().toUpperCase();
                if (!Set.of("GET", "POST", "PUT", "PATCH", "DELETE").contains(method)) {
                    continue;
                }
                String opKey = method + " " + path;
                JsonNode operation = methodEntry.getValue();
                JsonNode security = operation.path("security");

                if (PUBLIC_OPERATIONS.contains(opKey)) {
                    seenPublicOps.add(opKey);
                    assertThat(security.isArray())
                            .as("Public operation %s should declare explicit empty security array", opKey)
                            .isTrue();
                    assertThat(security)
                            .as("Public operation %s should not require bearerAuth", opKey)
                            .isEmpty();
                } else {
                    boolean hasBearerAuth = false;
                    if (security.isArray()) {
                        for (JsonNode req : security) {
                            if (req.has("bearerAuth")) {
                                hasBearerAuth = true;
                                break;
                            }
                        }
                    } else if (security.isMissingNode()) {
                        for (JsonNode req : openApi.path("security")) {
                            if (req.has("bearerAuth")) {
                                hasBearerAuth = true;
                                break;
                            }
                        }
                    }
                    assertThat(hasBearerAuth)
                            .as("Protected operation %s should require bearerAuth", opKey)
                            .isTrue();
                }
            }
        }

        assertThat(seenPublicOps).containsExactlyInAnyOrderElementsOf(PUBLIC_OPERATIONS);

        // Explicitly confirm protected Auth endpoints retained bearerAuth
        assertThat(openApi.path("paths").path("/api/v1/auth/logout-all").path("post").path("security").toString())
                .contains("bearerAuth");
        assertThat(openApi.path("paths").path("/api/v1/auth/me").path("get").path("security").toString())
                .contains("bearerAuth");
    }

    @Test
    void allPaginatedEndpoints_expandPageableIntoPageSizeAndSortQueryParams() {
        JsonNode paths = openApi.path("paths");

        for (String path : PAGINATED_ENDPOINTS) {
            JsonNode getOp = paths.path(path).path("get");
            assertThat(getOp.isMissingNode())
                    .as("GET operation must exist for paginated path %s", path)
                    .isFalse();

            JsonNode params = getOp.path("parameters");
            List<String> queryParamNames = new ArrayList<>();
            JsonNode sortParam = null;
            for (JsonNode param : params) {
                if ("query".equals(param.path("in").asText())) {
                    String name = param.path("name").asText();
                    queryParamNames.add(name);
                    if ("sort".equals(name)) {
                        sortParam = param;
                    }
                }
            }

            assertThat(queryParamNames)
                    .as("Paginated endpoint %s should expose expanded page/size/sort params", path)
                    .contains("page", "size", "sort")
                    .doesNotContain("pageable");

            assertThat(sortParam).isNotNull();
            assertThat(sortParam.toString())
                    .as("Sort parameter on %s must not contain placeholder [\"string\"] example", path)
                    .doesNotContain("[\"string\"]");
        }
    }

    @Test
    void allPdfDownloadEndpoints_declareApplicationPdfMediaType() {
        JsonNode paths = openApi.path("paths");

        for (String path : PDF_DOWNLOAD_ENDPOINTS) {
            JsonNode okResponse = paths.path(path).path("get").path("responses").path("200");
            assertThat(okResponse.isMissingNode())
                    .as("GET 200 response must exist for PDF download path %s", path)
                    .isFalse();

            JsonNode content = okResponse.path("content");
            assertThat(content.has(MediaType.APPLICATION_PDF_VALUE))
                    .as("Endpoint %s should advertise application/pdf response content", path)
                    .isTrue();
            assertThat(content.path(MediaType.APPLICATION_PDF_VALUE).path("schema").path("format").asText())
                    .as("PDF schema on %s should use binary format", path)
                    .isEqualTo("binary");
        }
    }

    @Test
    void allEndpoints_exposeStandardizedApiResponsesIncludingPt018CompanyDraftDelete() {
        JsonNode paths = openApi.path("paths");

        for (Map.Entry<String, JsonNode> pathEntry : paths.properties()) {
            String path = pathEntry.getKey();
            for (Map.Entry<String, JsonNode> methodEntry : pathEntry.getValue().properties()) {
                String method = methodEntry.getKey().toUpperCase();
                if (!Set.of("GET", "POST", "PUT", "PATCH", "DELETE").contains(method)) {
                    continue;
                }
                String opKey = method + " " + path;
                JsonNode responses = methodEntry.getValue().path("responses");
                assertThat(responses.isObject() && !responses.isEmpty())
                        .as("Operation %s should declare @ApiResponses", opKey)
                        .isTrue();

                if (!PUBLIC_OPERATIONS.contains(opKey)) {
                    assertThat(responses.has("401"))
                            .as("Authenticated operation %s should document 401 response", opKey)
                            .isTrue();
                    if (!"POST /api/v1/auth/logout-all".equals(opKey)) {
                        assertThat(responses.has("403"))
                                .as("Role-protected operation %s should document 403 response", opKey)
                                .isTrue();
                    }
                }
            }
        }

        JsonNode logoutAllResponses = paths.path("/api/v1/auth/logout-all").path("post").path("responses");
        assertThat(logoutAllResponses.has("200")).isTrue();
        assertThat(logoutAllResponses.has("401")).isTrue();

        JsonNode companyDeleteOp = paths.path("/api/v1/offers/company/{offerId}").path("delete");
        assertThat(companyDeleteOp.isMissingNode()).isFalse();
        assertThat(companyDeleteOp.path("responses").has("200")).isTrue();
        assertThat(companyDeleteOp.path("responses").has("400")).isTrue();
        assertThat(companyDeleteOp.path("responses").has("401")).isTrue();
        assertThat(companyDeleteOp.path("responses").has("403")).isTrue();
        assertThat(companyDeleteOp.path("responses").has("404")).isTrue();
    }

    @Test
    void correctedOperations_exposeAccurateServiceAlignedErrorStatusCodes() {
        JsonNode paths = openApi.path("paths");

        // AdminUserController
        JsonNode updateBranchAdminResponses = paths.path("/api/v1/admin/users/{userId}").path("put").path("responses");
        assertThat(updateBranchAdminResponses.path("400").path("description").asText())
                .doesNotContain("BRANCH_ADMIN");
        assertThat(updateBranchAdminResponses.path("403").path("description").asText())
                .contains("role escalation")
                .contains("BRANCH_ADMIN");
        assertThat(updateBranchAdminResponses.has("409")).isTrue();

        JsonNode changeBranchResponses = paths.path("/api/v1/admin/users/{userId}/branch").path("patch").path("responses");
        assertThat(changeBranchResponses.path("403").path("description").asText())
                .contains("SUPER_ADMIN");

        JsonNode updateStatusResponses = paths.path("/api/v1/admin/users/{userId}/status").path("patch").path("responses");
        assertThat(updateStatusResponses.path("400").path("description").asText())
                .doesNotContain("Self-disable")
                .doesNotContain("SUPER_ADMIN");
        assertThat(updateStatusResponses.path("403").path("description").asText())
                .contains("self-disable")
                .contains("SUPER_ADMIN");

        // OfferController.acceptOffer
        JsonNode acceptOfferResponses = paths.path("/api/v1/offers/me/{offerId}/accept").path("patch").path("responses");
        assertThat(acceptOfferResponses.path("400").path("description").asText())
                .contains("opted out")
                .doesNotContain("already placed");
        assertThat(acceptOfferResponses.has("409")).isTrue();
        assertThat(acceptOfferResponses.path("409").path("description").asText())
                .contains("already been accepted");

        // ResumeController.uploadResume and replaceResume
        JsonNode uploadResumeResponses = paths.path("/api/v1/resumes/me").path("post").path("responses");
        assertThat(uploadResumeResponses.path("400").path("description").asText())
                .doesNotContain("already exists");
        assertThat(uploadResumeResponses.has("409")).isTrue();
        assertThat(uploadResumeResponses.path("409").path("description").asText())
                .contains("Active resume already exists");
        assertThat(uploadResumeResponses.has("413")).isTrue();

        JsonNode replaceResumeResponses = paths.path("/api/v1/resumes/me").path("put").path("responses");
        assertThat(replaceResumeResponses.has("409")).isTrue();
        assertThat(replaceResumeResponses.has("413")).isTrue();

        // AuthController.register, verifyEmail, resendOtp, me
        JsonNode registerResponses = paths.path("/api/v1/auth/register").path("post").path("responses");
        assertThat(registerResponses.has("201")).isTrue();
        assertThat(registerResponses.has("403")).isTrue();
        assertThat(registerResponses.path("403").path("description").asText())
                .contains("STUDENT and COMPANY");
        assertThat(registerResponses.has("409")).isTrue();
        assertThat(registerResponses.has("429")).isTrue();
        assertThat(registerResponses.has("503")).isTrue();

        JsonNode verifyEmailResponses = paths.path("/api/v1/auth/verify-email").path("post").path("responses");
        assertThat(verifyEmailResponses.path("400").path("description").asText())
                .doesNotContain("exhausted");
        assertThat(verifyEmailResponses.has("429")).isTrue();
        assertThat(verifyEmailResponses.path("429").path("description").asText())
                .contains("Maximum incorrect OTP");

        JsonNode resendOtpResponses = paths.path("/api/v1/auth/resend-otp").path("post").path("responses");
        assertThat(resendOtpResponses.path("400").path("description").asText())
                .doesNotContain("resend limits");
        assertThat(resendOtpResponses.has("429")).isTrue();
        assertThat(resendOtpResponses.path("429").path("description").asText())
                .contains("cooldown")
                .contains("resend-window");
        assertThat(resendOtpResponses.has("503")).isTrue();

        JsonNode meResponses = paths.path("/api/v1/auth/me").path("get").path("responses");
        assertThat(meResponses.has("401")).isTrue();
        assertThat(meResponses.has("403")).isTrue();
        assertThat(meResponses.has("404")).isTrue();

        // NotificationController.createAnnouncement
        JsonNode announcementResponses = paths.path("/api/v1/notifications/admin/announcements").path("post").path("responses");
        assertThat(announcementResponses.has("201")).isTrue();
        assertThat(announcementResponses.has("404")).isTrue();
        assertThat(announcementResponses.path("404").path("description").asText())
                .contains("recipient users");
    }
}
