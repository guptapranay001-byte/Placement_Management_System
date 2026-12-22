package com.placement.company.controller;

import com.placement.common.response.ApiResponse;
import com.placement.common.response.PagedResponse;
import com.placement.company.dto.*;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.service.CompanyService;
import com.placement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * REST endpoints for company self-service profile management and admin verification.
 */
@RestController
@RequestMapping("/api/v1/companies")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Companies", description = "Company profile management, recruiter details, and admin verification")
public class CompanyController {

    private final CompanyService companyService;

    @PostMapping("/me")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Create the authenticated company's profile")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Company profile created successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Company access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Company profile or name already exists")
    })
    public ResponseEntity<ApiResponse<CompanyProfileResponse>> createOwnProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CompanyProfileRequest request
    ) {
        CompanyProfileResponse created = companyService.createOwnProfile(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Company profile created successfully", created));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Retrieve the authenticated company's profile")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company profile fetched"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Company access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Company profile not found")
    })
    public ResponseEntity<ApiResponse<CompanyProfileResponse>> getOwnProfile(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        CompanyProfileResponse profile = companyService.getOwnProfile(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Company profile fetched", profile));
    }

    @PutMapping("/me")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Update the authenticated company's profile")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company profile updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Company access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Company profile not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Company name conflict")
    })
    public ResponseEntity<ApiResponse<CompanyProfileResponse>> updateOwnProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CompanyProfileRequest request
    ) {
        CompanyProfileResponse updated = companyService.updateOwnProfile(principal.getId(), request);
        return ResponseEntity.ok(ApiResponse.ok("Company profile updated successfully", updated));
    }

    @PatchMapping("/me/recruiter")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Update primary recruiter contact details for the authenticated company")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Recruiter details updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Company access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Company profile not found")
    })
    public ResponseEntity<ApiResponse<CompanyProfileResponse>> updateOwnRecruiterInfo(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody UpdateRecruiterInfoRequest request
    ) {
        CompanyProfileResponse updated = companyService.updateOwnRecruiterInfo(principal.getId(), request);
        return ResponseEntity.ok(ApiResponse.ok("Recruiter details updated successfully", updated));
    }

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: create a company profile linked to an existing COMPANY user")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Company record created successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or target user is not COMPANY"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Target company user not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Company profile or name already exists")
    })
    public ResponseEntity<ApiResponse<CompanyProfileResponse>> createCompanyByAdmin(
            @Valid @RequestBody AdminCreateCompanyRequest request
    ) {
        CompanyProfileResponse created = companyService.createCompanyByAdmin(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Company record created successfully", created));
    }

    @GetMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: list and filter companies with pagination")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Companies fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required")
    })
    public ResponseEntity<ApiResponse<PagedResponse<CompanySummaryResponse>>> listCompanies(
            @RequestParam(required = false) String industry,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) CompanySize companySize,
            @RequestParam(required = false) CompanyVerificationStatus verificationStatus,
            @RequestParam(required = false) String search,
            @ParameterObject
            @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<CompanySummaryResponse> companies = companyService.listCompanies(
                industry, location, companySize, verificationStatus, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Companies fetched successfully", companies));
    }

    @GetMapping("/unprofiled-users")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: list registered COMPANY users who do not yet have a company profile")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Unprofiled company users fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required")
    })
    public ResponseEntity<ApiResponse<PagedResponse<UnprofiledCompanyUserResponse>>> listUnprofiledCompanyUsers(
            @RequestParam(required = false) String search,
            @ParameterObject
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<UnprofiledCompanyUserResponse> users = companyService.listUnprofiledCompanyUsers(search, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Unprofiled company users fetched successfully", users));
    }

    @GetMapping("/{companyId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: fetch full company profile by company ID")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company record fetched"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Company record not found")
    })
    public ResponseEntity<ApiResponse<CompanyProfileResponse>> getCompanyById(@PathVariable Long companyId) {
        CompanyProfileResponse profile = companyService.getCompanyById(companyId);
        return ResponseEntity.ok(ApiResponse.ok("Company record fetched", profile));
    }

    @PutMapping("/{companyId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: update a company profile")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company record updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Company record not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Company name conflict")
    })
    public ResponseEntity<ApiResponse<CompanyProfileResponse>> updateCompanyByAdmin(
            @PathVariable Long companyId,
            @Valid @RequestBody CompanyProfileRequest request
    ) {
        CompanyProfileResponse updated = companyService.updateCompanyByAdmin(companyId, request);
        return ResponseEntity.ok(ApiResponse.ok("Company record updated successfully", updated));
    }

    @PatchMapping("/{companyId}/verification")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: verify or reject a company profile")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company verification status updated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Company record not found")
    })
    public ResponseEntity<ApiResponse<CompanyProfileResponse>> updateVerificationStatus(
            @PathVariable Long companyId,
            @AuthenticationPrincipal UserPrincipal adminPrincipal,
            @Valid @RequestBody CompanyVerificationRequest request
    ) {
        CompanyProfileResponse updated = companyService.updateVerificationStatus(
                companyId, adminPrincipal.getId(), request
        );
        return ResponseEntity.ok(ApiResponse.ok("Company verification status updated", updated));
    }

    @PatchMapping("/{companyId}/account-status")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: enable or disable the associated COMPANY user account")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company account status updated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Company record not found")
    })
    public ResponseEntity<ApiResponse<CompanyProfileResponse>> updateCompanyAccountStatus(
            @PathVariable Long companyId,
            @Valid @RequestBody CompanyAccountStatusRequest request
    ) {
        CompanyProfileResponse updated = companyService.updateCompanyAccountStatus(companyId, request);
        return ResponseEntity.ok(ApiResponse.ok("Company account status updated", updated));
    }

    @DeleteMapping("/{companyId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: delete a company profile record")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company profile deleted successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Company record not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Company has existing placement drives")
    })
    public ResponseEntity<ApiResponse<Void>> deleteCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long companyId
    ) {
        companyService.deleteCompany(principal.getId(), companyId);
        return ResponseEntity.ok(ApiResponse.ok("Company profile deleted successfully", null));
    }
}
