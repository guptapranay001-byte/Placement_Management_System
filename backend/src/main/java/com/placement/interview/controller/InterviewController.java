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
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
@Tag(name = "Interviews", description = "Interview scheduling, rescheduling, status updates, and evaluation feedback")
public class InterviewController {

    private final InterviewService interviewService;

    // --- Admin Endpoints ---

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: schedule an interview round")
    public ResponseEntity<ApiResponse<InterviewResponse>> scheduleInterviewByAdmin(
            @Valid @RequestBody ScheduleInterviewRequest request
    ) {
        InterviewResponse created = interviewService.scheduleInterviewByAdmin(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Interview scheduled successfully", created));
    }

    @GetMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: list all interviews with filters and pagination")
    public ResponseEntity<ApiResponse<PagedResponse<InterviewSummaryResponse>>> listInterviewsForAdmin(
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
            @PageableDefault(size = 20, sort = "scheduledAt", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        PagedResponse<InterviewSummaryResponse> page = interviewService.listInterviewsForAdmin(
                applicationId, studentId, driveId, companyId, status, interviewType, interviewMode,
                scheduledFrom, scheduledTo, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Interviews fetched successfully", page));
    }

    @GetMapping("/{interviewId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: view interview details")
    public ResponseEntity<ApiResponse<InterviewResponse>> getInterviewForAdmin(@PathVariable Long interviewId) {
        InterviewResponse response = interviewService.getInterviewForAdmin(interviewId);
        return ResponseEntity.ok(ApiResponse.ok("Interview fetched successfully", response));
    }

    @PutMapping("/{interviewId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: update or reschedule an interview")
    public ResponseEntity<ApiResponse<InterviewResponse>> updateInterviewByAdmin(
            @PathVariable Long interviewId,
            @Valid @RequestBody UpdateInterviewRequest request
    ) {
        InterviewResponse updated = interviewService.updateInterviewByAdmin(interviewId, request);
        return ResponseEntity.ok(ApiResponse.ok("Interview updated successfully", updated));
    }

    @PatchMapping("/{interviewId}/status")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: update interview status")
    public ResponseEntity<ApiResponse<InterviewResponse>> updateInterviewStatusByAdmin(
            @PathVariable Long interviewId,
            @Valid @RequestBody UpdateInterviewStatusRequest request
    ) {
        InterviewResponse updated = interviewService.updateInterviewStatusByAdmin(interviewId, request);
        return ResponseEntity.ok(ApiResponse.ok("Interview status updated successfully", updated));
    }

    @PatchMapping("/{interviewId}/feedback")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: submit interview feedback")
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
    public ResponseEntity<ApiResponse<Void>> deleteInterviewByAdmin(@PathVariable Long interviewId) {
        interviewService.deleteInterviewByAdmin(interviewId);
        return ResponseEntity.ok(ApiResponse.ok("Interview deleted successfully", null));
    }

    // --- Company Endpoints ---

    @PostMapping("/company")
    @PreAuthorize("hasRole('COMPANY')")
    @Operation(summary = "Company: schedule an interview for an applicant on its own drive")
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
            @PageableDefault(size = 20, sort = "scheduledAt", direction = Sort.Direction.ASC) Pageable pageable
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
    public ResponseEntity<ApiResponse<PagedResponse<InterviewSummaryResponse>>> listMyInterviews(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) InterviewStatus status,
            @RequestParam(required = false) InterviewType interviewType,
            @RequestParam(required = false) InterviewMode interviewMode,
            @PageableDefault(size = 20, sort = "scheduledAt", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        PagedResponse<InterviewSummaryResponse> page = interviewService.listMyInterviews(
                principal.getId(), status, interviewType, interviewMode, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Interviews fetched successfully", page));
    }

    @GetMapping("/me/{interviewId}")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: view details of an owned interview without confidential internal feedback")
    public ResponseEntity<ApiResponse<InterviewResponse>> getMyInterview(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long interviewId
    ) {
        InterviewResponse response = interviewService.getMyInterview(principal.getId(), interviewId);
        return ResponseEntity.ok(ApiResponse.ok("Interview fetched successfully", response));
    }
}
