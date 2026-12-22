package com.placement.interview.controller;

import com.placement.common.response.ApiResponse;
import com.placement.common.response.PagedResponse;
import com.placement.interview.dto.*;
import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewStatus;
import com.placement.interview.entity.InterviewType;
import com.placement.interview.service.InterviewService;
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
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

/**
 * REST endpoints for admin interview coordination, company interview rounds & evaluation,
 * and student schedule viewing.
 */
@RestController
@RequestMapping("/api/v1/interviews")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Interviews", description = "Interview scheduling, rescheduling, status updates, and evaluation feedback")
public class InterviewController {

    private final InterviewService interviewService;

    // --- Admin Endpoints ---

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: schedule an interview round (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Interview scheduled successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or application ineligible"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or application outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Application not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Duplicate round number or schedule conflict")
    })
    public ResponseEntity<ApiResponse<InterviewResponse>> scheduleInterviewByAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ScheduleInterviewRequest request
    ) {
        InterviewResponse created = interviewService.scheduleInterviewByAdmin(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Interview scheduled successfully", created));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: list interviews with filters and pagination (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Interviews fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or cross-branch access denied")
    })
    public ResponseEntity<ApiResponse<PagedResponse<InterviewSummaryResponse>>> listInterviewsForAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long applicationId,
            @RequestParam(required = false) Long studentId,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) InterviewStatus status,
            @RequestParam(required = false) InterviewType interviewType,
            @RequestParam(required = false) InterviewMode interviewMode,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime scheduledFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime scheduledTo,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String branch,
            @ParameterObject @PageableDefault(size = 20, sort = "scheduledAt", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        PagedResponse<InterviewSummaryResponse> page = interviewService.listInterviewsForAdmin(
                principal.getId(), applicationId, studentId, driveId, companyId, status, interviewType, interviewMode,
                scheduledFrom, scheduledTo, search, branch, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Interviews fetched successfully", page));
    }

    @GetMapping("/{interviewId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: view interview details (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Interview fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or interview outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Interview not found")
    })
    public ResponseEntity<ApiResponse<InterviewResponse>> getInterviewForAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long interviewId
    ) {
        InterviewResponse response = interviewService.getInterviewForAdmin(principal.getId(), interviewId);
        return ResponseEntity.ok(ApiResponse.ok("Interview fetched successfully", response));
    }

    @PutMapping("/{interviewId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: update or reschedule an interview (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Interview updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or terminal status restriction"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or interview outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Interview not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Duplicate round number or schedule conflict")
    })
    public ResponseEntity<ApiResponse<InterviewResponse>> updateInterviewByAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long interviewId,
            @Valid @RequestBody UpdateInterviewRequest request
    ) {
        InterviewResponse updated = interviewService.updateInterviewByAdmin(principal.getId(), interviewId, request);
        return ResponseEntity.ok(ApiResponse.ok("Interview updated successfully", updated));
    }

    @PatchMapping("/{interviewId}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: update interview status (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Interview status updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid status transition or validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or interview outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Interview not found")
    })
    public ResponseEntity<ApiResponse<InterviewResponse>> updateInterviewStatusByAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long interviewId,
            @Valid @RequestBody UpdateInterviewStatusRequest request
    ) {
        InterviewResponse updated = interviewService.updateInterviewStatusByAdmin(
                principal.getId(), interviewId, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Interview status updated successfully", updated));
    }

    @PatchMapping("/{interviewId}/feedback")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: submit interview feedback (branch-scoped for BRANCH_ADMIN)")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Interview feedback submitted successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or interview not eligible for feedback"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or interview outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Interview not found")
    })
    public ResponseEntity<ApiResponse<InterviewResponse>> submitFeedbackByAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long interviewId,
            @Valid @RequestBody InterviewFeedbackRequest request
    ) {
        InterviewResponse updated = interviewService.submitFeedbackByAdmin(principal.getId(), interviewId, request);
        return ResponseEntity.ok(ApiResponse.ok("Interview feedback submitted successfully", updated));
    }

    @DeleteMapping("/{interviewId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: delete an interview")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Interview deleted successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Interview not found")
    })
    public ResponseEntity<ApiResponse<Void>> deleteInterviewByAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long interviewId
    ) {
        interviewService.deleteInterviewByAdmin(principal.getId(), interviewId);
        return ResponseEntity.ok(ApiResponse.ok("Interview deleted successfully", null));
    }

    // --- Company Endpoints ---

    @PostMapping("/company")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: schedule an interview for an applicant on its own drive")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Interview scheduled successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or application ineligible"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Company access required or applicant belongs to another company"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Company profile or application not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Duplicate round number or schedule conflict")
    })
    public ResponseEntity<ApiResponse<InterviewResponse>> scheduleInterviewByCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody ScheduleInterviewRequest request
    ) {
        InterviewResponse created = interviewService.scheduleInterviewByCompany(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Interview scheduled successfully", created));
    }

    @GetMapping("/company")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: list interviews for its own placement drives")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Company interviews fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Company access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Company profile not found")
    })
    public ResponseEntity<ApiResponse<PagedResponse<InterviewSummaryResponse>>> listInterviewsForCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long applicationId,
            @RequestParam(required = false) Long driveId,
            @RequestParam(required = false) InterviewStatus status,
            @RequestParam(required = false) InterviewType interviewType,
            @RequestParam(required = false) InterviewMode interviewMode,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime scheduledFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime scheduledTo,
            @RequestParam(required = false) String search,
            @ParameterObject @PageableDefault(size = 20, sort = "scheduledAt", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        PagedResponse<InterviewSummaryResponse> page = interviewService.listInterviewsForCompany(
                principal.getId(), applicationId, driveId, status, interviewType, interviewMode,
                scheduledFrom, scheduledTo, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Company interviews fetched successfully", page));
    }

    @GetMapping("/company/{interviewId}")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: view details of an owned interview")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Interview fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied or interview belongs to another company"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Interview or company profile not found")
    })
    public ResponseEntity<ApiResponse<InterviewResponse>> getInterviewForCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long interviewId
    ) {
        InterviewResponse response = interviewService.getInterviewForCompany(principal.getId(), interviewId);
        return ResponseEntity.ok(ApiResponse.ok("Interview fetched successfully", response));
    }

    @PutMapping("/company/{interviewId}")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: reschedule or update an owned interview")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Interview updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or terminal status restriction"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied or interview belongs to another company"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Interview or company profile not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Duplicate round number or schedule conflict")
    })
    public ResponseEntity<ApiResponse<InterviewResponse>> updateInterviewByCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long interviewId,
            @Valid @RequestBody UpdateInterviewRequest request
    ) {
        InterviewResponse updated = interviewService.updateInterviewByCompany(principal.getId(), interviewId, request);
        return ResponseEntity.ok(ApiResponse.ok("Interview updated successfully", updated));
    }

    @PatchMapping("/company/{interviewId}/status")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: update status of an owned interview")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Interview status updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid status transition or validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied or interview belongs to another company"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Interview or company profile not found")
    })
    public ResponseEntity<ApiResponse<InterviewResponse>> updateInterviewStatusByCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long interviewId,
            @Valid @RequestBody UpdateInterviewStatusRequest request
    ) {
        InterviewResponse updated = interviewService.updateInterviewStatusByCompany(
                principal.getId(), interviewId, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Interview status updated successfully", updated));
    }

    @PatchMapping("/company/{interviewId}/feedback")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: submit feedback for an owned interview")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Interview feedback submitted successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or interview not eligible for feedback"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied or interview belongs to another company"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Interview or company profile not found")
    })
    public ResponseEntity<ApiResponse<InterviewResponse>> submitFeedbackByCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long interviewId,
            @Valid @RequestBody InterviewFeedbackRequest request
    ) {
        InterviewResponse updated = interviewService.submitFeedbackByCompany(
                principal.getId(), interviewId, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Interview feedback submitted successfully", updated));
    }

    // --- Student Endpoints ---

    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: list own scheduled interviews")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Interviews fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found")
    })
    public ResponseEntity<ApiResponse<PagedResponse<InterviewSummaryResponse>>> listMyInterviews(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) InterviewStatus status,
            @RequestParam(required = false) InterviewType interviewType,
            @RequestParam(required = false) InterviewMode interviewMode,
            @ParameterObject @PageableDefault(size = 20, sort = "scheduledAt", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        PagedResponse<InterviewSummaryResponse> page = interviewService.listMyInterviews(
                principal.getId(), status, interviewType, interviewMode, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Interviews fetched successfully", page));
    }

    @GetMapping("/me/{interviewId}")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: view details of an owned interview without confidential internal feedback")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Interview fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Interview not found")
    })
    public ResponseEntity<ApiResponse<InterviewResponse>> getMyInterview(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long interviewId
    ) {
        InterviewResponse response = interviewService.getMyInterview(principal.getId(), interviewId);
        return ResponseEntity.ok(ApiResponse.ok("Interview fetched successfully", response));
    }
}
