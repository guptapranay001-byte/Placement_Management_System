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
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
@Tag(name = "Offers", description = "Placement offer management, offer-letter PDFs, and student offer responses")
public class OfferController {

    private final OfferService offerService;

    // --- Admin Endpoints ---

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: create a draft placement offer for a selected application")
    public ResponseEntity<ApiResponse<OfferResponse>> createOfferByAdmin(
            @Valid @RequestBody CreateOfferRequest request
    ) {
        OfferResponse created = offerService.createOfferByAdmin(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Offer created successfully", created));
    }

    @GetMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: list all offers with filters and pagination")
    public ResponseEntity<ApiResponse<PagedResponse<OfferSummaryResponse>>> listOffersForAdmin(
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
            @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<OfferSummaryResponse> page = offerService.listOffersForAdmin(
                studentId, companyId, driveId, status, employmentType, minCtcLpa, maxCtcLpa,
                releaseFrom, releaseTo, expiryFrom, expiryTo, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Offers fetched successfully", page));
    }

    @GetMapping("/{offerId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: view offer details")
    public ResponseEntity<ApiResponse<OfferResponse>> getOfferForAdmin(@PathVariable Long offerId) {
        OfferResponse response = offerService.getOfferForAdmin(offerId);
        return ResponseEntity.ok(ApiResponse.ok("Offer details fetched successfully", response));
    }

    @PutMapping("/{offerId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: update a draft offer")
    public ResponseEntity<ApiResponse<OfferResponse>> updateDraftOfferByAdmin(
            @PathVariable Long offerId,
            @Valid @RequestBody UpdateOfferRequest request
    ) {
        OfferResponse updated = offerService.updateDraftOfferByAdmin(offerId, request);
        return ResponseEntity.ok(ApiResponse.ok("Draft offer updated successfully", updated));
    }

    @PatchMapping("/{offerId}/release")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: release a draft offer to the student")
    public ResponseEntity<ApiResponse<OfferResponse>> releaseOfferByAdmin(@PathVariable Long offerId) {
        OfferResponse released = offerService.releaseOfferByAdmin(offerId);
        return ResponseEntity.ok(ApiResponse.ok("Offer released to student successfully", released));
    }

    @PatchMapping("/{offerId}/withdraw")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: withdraw a draft or pending offer")
    public ResponseEntity<ApiResponse<OfferResponse>> withdrawOfferByAdmin(
            @PathVariable Long offerId,
            @Valid @RequestBody(required = false) WithdrawOfferRequest request
    ) {
        OfferResponse withdrawn = offerService.withdrawOfferByAdmin(offerId, request);
        return ResponseEntity.ok(ApiResponse.ok("Offer withdrawn successfully", withdrawn));
    }

    @DeleteMapping("/{offerId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: delete a draft offer and clean up its offer letter")
    public ResponseEntity<ApiResponse<Void>> deleteDraftOfferByAdmin(@PathVariable Long offerId) {
        offerService.deleteDraftOfferByAdmin(offerId);
        return ResponseEntity.ok(ApiResponse.ok("Draft offer deleted successfully", null));
    }

    @PostMapping(value = "/{offerId}/letter", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: upload or replace the PDF offer letter for a draft or pending offer")
    public ResponseEntity<ApiResponse<OfferResponse>> uploadOfferLetterByAdmin(
            @PathVariable Long offerId,
            @RequestPart("file") MultipartFile file
    ) {
        OfferResponse updated = offerService.uploadOfferLetterByAdmin(offerId, file);
        return ResponseEntity.ok(ApiResponse.ok("Offer letter uploaded successfully", updated));
    }

    @GetMapping("/{offerId}/letter")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: download the offer letter PDF")
    public ResponseEntity<Resource> downloadOfferLetterByAdmin(@PathVariable Long offerId) {
        OfferLetterDownloadPayload payload = offerService.downloadOfferLetterByAdmin(offerId);
        return PdfFileSupport.toDownloadResponse(payload.resource(), payload.originalFilename(), payload.fileSize());
    }

    // --- Company Endpoints ---

    @PostMapping("/company")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: create a draft offer for a selected applicant on an owned drive")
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
            @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC) Pageable pageable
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
    public ResponseEntity<ApiResponse<OfferResponse>> withdrawOfferByCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId,
            @Valid @RequestBody(required = false) WithdrawOfferRequest request
    ) {
        OfferResponse withdrawn = offerService.withdrawOfferByCompany(principal.getId(), offerId, request);
        return ResponseEntity.ok(ApiResponse.ok("Offer withdrawn successfully", withdrawn));
    }

    @PostMapping(value = "/company/{offerId}/letter", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: upload or replace the offer letter PDF for an owned draft or pending offer")
    public ResponseEntity<ApiResponse<OfferResponse>> uploadOfferLetterByCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId,
            @RequestPart("file") MultipartFile file
    ) {
        OfferResponse updated = offerService.uploadOfferLetterByCompany(principal.getId(), offerId, file);
        return ResponseEntity.ok(ApiResponse.ok("Offer letter uploaded successfully", updated));
    }

    @GetMapping("/company/{offerId}/letter")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: download the offer letter PDF for an owned offer")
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
    public ResponseEntity<ApiResponse<PagedResponse<OfferSummaryResponse>>> listMyOffers(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) OfferStatus status,
            @PageableDefault(size = 20, sort = "offerReleaseDate", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<OfferSummaryResponse> page = offerService.listMyOffers(principal.getId(), status, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Offers fetched successfully", page));
    }

    @GetMapping("/me/{offerId}")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: view details of an owned released offer")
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
    public ResponseEntity<ApiResponse<OfferResponse>> rejectOffer(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId,
            @Valid @RequestBody(required = false) StudentOfferDecisionRequest request
    ) {
        OfferResponse rejected = offerService.rejectOffer(principal.getId(), offerId, request);
        return ResponseEntity.ok(ApiResponse.ok("Offer rejected successfully", rejected));
    }

    @GetMapping("/me/{offerId}/letter")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: download the offer letter PDF for an owned released offer")
    public ResponseEntity<Resource> downloadMyOfferLetter(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long offerId
    ) {
        OfferLetterDownloadPayload payload = offerService.downloadMyOfferLetter(principal.getId(), offerId);
        return PdfFileSupport.toDownloadResponse(payload.resource(), payload.originalFilename(), payload.fileSize());
    }
}
