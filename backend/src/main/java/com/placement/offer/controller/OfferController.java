package com.placement.offer.controller;

import com.placement.common.response.ApiResponse;
import com.placement.common.response.PagedResponse;
import com.placement.common.util.PdfFileSupport;
import com.placement.offer.dto.*;
import com.placement.offer.entity.OfferStatus;
import com.placement.offer.service.OfferService;
import com.placement.placement.entity.EmploymentType;
import com.placement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * REST endpoints for placement offer creation, release, withdrawal, letter upload/download,
 * and student acceptance/rejection workflows.
 */
@RestController
@RequestMapping("/api/v1/offers")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Offers", description = "Placement offer management, offer-letter PDFs, and student offer responses")
public class OfferController {

    private final OfferService offerService;

    // --- Admin Endpoints ---

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: create a draft placement offer for a selected application")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Draft offer created successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or application ineligible for offer"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Application not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Offer already exists for this application")
    })
    public ResponseEntity<ApiResponse<OfferResponse>> createOfferByAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateOfferRequest request
    ) {
        OfferResponse created = offerService.createOfferByAdmin(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Offer created successfully", created));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: list offers with filters and pagination (read-only, branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Offers fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or cross-branch access denied")
    })
    public ResponseEntity<ApiResponse<PagedResponse<OfferSummaryResponse>>> listOffersForAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long studentId,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) OfferStatus status,
            @RequestParam(required = false) EmploymentType employmentType,
            @RequestParam(required = false) BigDecimal minCtcLpa,
            @RequestParam(required = false) BigDecimal maxCtcLpa,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime releaseFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime releaseTo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime expiryFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime expiryTo,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String branch,
            @ParameterObject @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<OfferSummaryResponse> page = offerService.listOffersForAdmin(
                principal.getId(), studentId, companyId, driveId, status, employmentType, minCtcLpa, maxCtcLpa,
                releaseFrom, releaseTo, expiryFrom, expiryTo, search, branch, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Offers fetched successfully", page));
    }

    @GetMapping("/{offerId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: view offer details (read-only, branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Offer details fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or offer outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer not found")
    })
    public ResponseEntity<ApiResponse<OfferResponse>> getOfferForAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId
    ) {
        OfferResponse response = offerService.getOfferForAdmin(principal.getId(), offerId);
        return ResponseEntity.ok(ApiResponse.ok("Offer details fetched successfully", response));
    }

    @PutMapping("/{offerId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: update a draft offer")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Draft offer updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or offer is not DRAFT"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer not found")
    })
    public ResponseEntity<ApiResponse<OfferResponse>> updateDraftOfferByAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId,
            @Valid @RequestBody UpdateOfferRequest request
    ) {
        OfferResponse updated = offerService.updateDraftOfferByAdmin(principal.getId(), offerId, request);
        return ResponseEntity.ok(ApiResponse.ok("Draft offer updated successfully", updated));
    }

    @PatchMapping("/{offerId}/release")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: release a draft offer to the student")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Offer released successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Offer cannot be released in current state or expired"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer not found")
    })
    public ResponseEntity<ApiResponse<OfferResponse>> releaseOfferByAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId
    ) {
        OfferResponse released = offerService.releaseOfferByAdmin(principal.getId(), offerId);
        return ResponseEntity.ok(ApiResponse.ok("Offer released to student successfully", released));
    }

    @PatchMapping("/{offerId}/withdraw")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: withdraw a draft or pending offer")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Offer withdrawn successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Offer cannot be withdrawn in current status"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer not found")
    })
    public ResponseEntity<ApiResponse<OfferResponse>> withdrawOfferByAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId,
            @Valid @RequestBody(required = false) WithdrawOfferRequest request
    ) {
        OfferResponse withdrawn = offerService.withdrawOfferByAdmin(principal.getId(), offerId, request);
        return ResponseEntity.ok(ApiResponse.ok("Offer withdrawn successfully", withdrawn));
    }

    @DeleteMapping("/{offerId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: delete a draft offer and clean up its offer letter")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Draft offer deleted successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Only DRAFT offers can be deleted"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer not found")
    })
    public ResponseEntity<ApiResponse<Void>> deleteDraftOfferByAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId
    ) {
        offerService.deleteDraftOfferByAdmin(principal.getId(), offerId);
        return ResponseEntity.ok(ApiResponse.ok("Draft offer deleted successfully", null));
    }

    @PostMapping(value = "/{offerId}/letter", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: upload or replace the PDF offer letter for a draft or pending offer")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Offer letter uploaded successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid PDF file or offer status restriction"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "413", description = "Uploaded file exceeds size limit")
    })
    public ResponseEntity<ApiResponse<OfferResponse>> uploadOfferLetterByAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId,
            @RequestPart("file") MultipartFile file
    ) {
        OfferResponse updated = offerService.uploadOfferLetterByAdmin(principal.getId(), offerId, file);
        return ResponseEntity.ok(ApiResponse.ok("Offer letter uploaded successfully", updated));
    }

    @GetMapping(value = "/{offerId}/letter", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: download the offer letter PDF (read-only, branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Offer letter PDF streamed successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or offer outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer or offer letter PDF not found")
    })
    public ResponseEntity<Resource> downloadOfferLetterByAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId
    ) {
        OfferLetterDownloadPayload payload = offerService.downloadOfferLetterByAdmin(principal.getId(), offerId);
        return PdfFileSupport.toDownloadResponse(payload.resource(), payload.originalFilename(), payload.fileSize());
    }

    // --- Company Endpoints ---

    @PostMapping("/company")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: create a draft offer for a selected applicant on an owned drive")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Draft offer created successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or applicant ineligible for offer"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Company access required or applicant belongs to another company"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Company profile or application not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Offer already exists for this application")
    })
    public ResponseEntity<ApiResponse<OfferResponse>> createOfferByCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateOfferRequest request
    ) {
        OfferResponse created = offerService.createOfferByCompany(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Offer created successfully", created));
    }

    @GetMapping("/company")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: list offers for the authenticated company's drives")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company offers fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Company access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Company profile not found")
    })
    public ResponseEntity<ApiResponse<PagedResponse<OfferSummaryResponse>>> listOffersForCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) OfferStatus status,
            @RequestParam(required = false) EmploymentType employmentType,
            @RequestParam(required = false) BigDecimal minCtcLpa,
            @RequestParam(required = false) BigDecimal maxCtcLpa,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime releaseFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime releaseTo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime expiryFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime expiryTo,
            @RequestParam(required = false) String search,
            @ParameterObject @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<OfferSummaryResponse> page = offerService.listOffersForCompany(
                principal.getId(), driveId, status, employmentType, minCtcLpa, maxCtcLpa,
                releaseFrom, releaseTo, expiryFrom, expiryTo, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Company offers fetched successfully", page));
    }

    @GetMapping("/company/{offerId}")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: view details of an owned offer")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Offer details fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied or offer belongs to another company"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer or company profile not found")
    })
    public ResponseEntity<ApiResponse<OfferResponse>> getOfferForCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId
    ) {
        OfferResponse response = offerService.getOfferForCompany(principal.getId(), offerId);
        return ResponseEntity.ok(ApiResponse.ok("Offer details fetched successfully", response));
    }

    @PutMapping("/company/{offerId}")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: update an owned draft offer")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Draft offer updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or offer is not DRAFT"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied or offer belongs to another company"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer or company profile not found")
    })
    public ResponseEntity<ApiResponse<OfferResponse>> updateDraftOfferByCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId,
            @Valid @RequestBody UpdateOfferRequest request
    ) {
        OfferResponse updated = offerService.updateDraftOfferByCompany(principal.getId(), offerId, request);
        return ResponseEntity.ok(ApiResponse.ok("Draft offer updated successfully", updated));
    }

    @PatchMapping("/company/{offerId}/release")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: release an owned draft offer to the student")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Offer released successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Offer cannot be released in current state or expired"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied or offer belongs to another company"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer or company profile not found")
    })
    public ResponseEntity<ApiResponse<OfferResponse>> releaseOfferByCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId
    ) {
        OfferResponse released = offerService.releaseOfferByCompany(principal.getId(), offerId);
        return ResponseEntity.ok(ApiResponse.ok("Offer released to student successfully", released));
    }

    @PatchMapping("/company/{offerId}/withdraw")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: withdraw an owned draft or pending offer")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Offer withdrawn successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Offer cannot be withdrawn in current status"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied or offer belongs to another company"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer or company profile not found")
    })
    public ResponseEntity<ApiResponse<OfferResponse>> withdrawOfferByCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId,
            @Valid @RequestBody(required = false) WithdrawOfferRequest request
    ) {
        OfferResponse withdrawn = offerService.withdrawOfferByCompany(principal.getId(), offerId, request);
        return ResponseEntity.ok(ApiResponse.ok("Offer withdrawn successfully", withdrawn));
    }

    @DeleteMapping("/company/{offerId}")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: delete an owned draft offer and clean up its offer letter")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Draft offer deleted successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Only DRAFT offers can be deleted"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied or offer belongs to another company"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer or company profile not found")
    })
    public ResponseEntity<ApiResponse<Void>> deleteDraftOfferByCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId
    ) {
        offerService.deleteDraftOfferByCompany(principal.getId(), offerId);
        return ResponseEntity.ok(ApiResponse.ok("Draft offer deleted successfully", null));
    }

    @PostMapping(value = "/company/{offerId}/letter", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: upload or replace the offer letter PDF for an owned draft or pending offer")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Offer letter uploaded successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid PDF file or offer status restriction"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied or offer belongs to another company"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer or company profile not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "413", description = "Uploaded file exceeds size limit")
    })
    public ResponseEntity<ApiResponse<OfferResponse>> uploadOfferLetterByCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId,
            @RequestPart("file") MultipartFile file
    ) {
        OfferResponse updated = offerService.uploadOfferLetterByCompany(principal.getId(), offerId, file);
        return ResponseEntity.ok(ApiResponse.ok("Offer letter uploaded successfully", updated));
    }

    @GetMapping(value = "/company/{offerId}/letter", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: download the offer letter PDF for an owned offer")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Offer letter PDF streamed successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied or offer belongs to another company"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer, offer letter PDF, or company profile not found")
    })
    public ResponseEntity<Resource> downloadOfferLetterByCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId
    ) {
        OfferLetterDownloadPayload payload = offerService.downloadOfferLetterByCompany(principal.getId(), offerId);
        return PdfFileSupport.toDownloadResponse(payload.resource(), payload.originalFilename(), payload.fileSize());
    }

    // --- Student Endpoints ---

    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: list released offers addressed to the authenticated student")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Offers fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found")
    })
    public ResponseEntity<ApiResponse<PagedResponse<OfferSummaryResponse>>> listMyOffers(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) OfferStatus status,
            @ParameterObject @PageableDefault(size = 20, sort = "offerReleaseDate", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<OfferSummaryResponse> page = offerService.listMyOffers(principal.getId(), status, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Offers fetched successfully", page));
    }

    @GetMapping("/me/{offerId}")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: view details of an owned released offer")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Offer details fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer or student profile not found")
    })
    public ResponseEntity<ApiResponse<OfferResponse>> getMyOffer(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId
    ) {
        OfferResponse response = offerService.getMyOffer(principal.getId(), offerId);
        return ResponseEntity.ok(ApiResponse.ok("Offer details fetched successfully", response));
    }

    @PatchMapping("/me/{offerId}/accept")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: accept a pending offer before its expiry date")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Offer accepted successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Offer expired, not PENDING, or student opted out of placement"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer or student profile not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Multiple offer acceptance prohibited; an offer has already been accepted")
    })
    public ResponseEntity<ApiResponse<OfferResponse>> acceptOffer(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId,
            @Valid @RequestBody(required = false) StudentOfferDecisionRequest request
    ) {
        OfferResponse accepted = offerService.acceptOffer(principal.getId(), offerId, request);
        return ResponseEntity.ok(ApiResponse.ok("Offer accepted successfully", accepted));
    }

    @PatchMapping("/me/{offerId}/reject")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: reject a pending offer before its expiry date")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Offer rejected successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Offer expired or not PENDING"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer or student profile not found")
    })
    public ResponseEntity<ApiResponse<OfferResponse>> rejectOffer(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId,
            @Valid @RequestBody(required = false) StudentOfferDecisionRequest request
    ) {
        OfferResponse rejected = offerService.rejectOffer(principal.getId(), offerId, request);
        return ResponseEntity.ok(ApiResponse.ok("Offer rejected successfully", rejected));
    }

    @GetMapping(value = "/me/{offerId}/letter", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: download the offer letter PDF for an owned released offer")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Offer letter PDF streamed successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Offer, offer letter PDF, or student profile not found")
    })
    public ResponseEntity<Resource> downloadMyOfferLetter(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId
    ) {
        OfferLetterDownloadPayload payload = offerService.downloadMyOfferLetter(principal.getId(), offerId);
        return PdfFileSupport.toDownloadResponse(payload.resource(), payload.originalFilename(), payload.fileSize());
    }
}
