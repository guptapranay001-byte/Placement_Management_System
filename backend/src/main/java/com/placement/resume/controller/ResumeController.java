package com.placement.resume.controller;

import com.placement.common.response.ApiResponse;
import com.placement.common.util.PdfFileSupport;
import com.placement.resume.dto.ResumeDownloadPayload;
import com.placement.resume.dto.ResumeResponse;
import com.placement.resume.dto.ResumeVersionHistoryResponse;
import com.placement.resume.service.ResumeService;
import com.placement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * REST endpoints for PDF resume upload, replacement, version history, secure download, and deletion.
 */
@RestController
@RequestMapping("/api/v1/resumes")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Resumes", description = "Student resume upload/versioning and Admin resume management")
public class ResumeController {

    private final ResumeService resumeService;

    @PostMapping(value = "/me", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: upload initial PDF resume")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Resume uploaded successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid PDF file"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Active resume already exists or concurrent resume operation conflicted"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "413", description = "Uploaded file exceeds size limit")
    })
    public ResponseEntity<ApiResponse<ResumeResponse>> uploadResume(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestPart("file") MultipartFile file
    ) {
        ResumeResponse uploaded = resumeService.uploadResume(principal.getId(), file);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Resume uploaded successfully", uploaded));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: fetch current active resume metadata")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Active resume fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile or active resume not found")
    })
    public ResponseEntity<ApiResponse<ResumeResponse>> getCurrentResume(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ResumeResponse resume = resumeService.getCurrentResumeForStudent(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Active resume fetched successfully", resume));
    }

    @GetMapping(value = "/me/download", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: download current active resume PDF")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Resume PDF streamed successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile or active resume not found")
    })
    public ResponseEntity<Resource> downloadCurrentResume(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ResumeDownloadPayload payload = resumeService.downloadCurrentResumeForStudent(principal.getId());
        return toDownloadResponse(payload);
    }

    @PutMapping(value = "/me", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: replace current active resume with a new version")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Resume replaced successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid PDF file"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Concurrent resume operation conflicted"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "413", description = "Uploaded file exceeds size limit")
    })
    public ResponseEntity<ApiResponse<ResumeResponse>> replaceResume(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestPart("file") MultipartFile file
    ) {
        ResumeResponse replaced = resumeService.replaceResume(principal.getId(), file);
        return ResponseEntity.ok(ApiResponse.ok("Resume replaced successfully", replaced));
    }

    @GetMapping("/me/versions")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: list resume version history")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Resume version history fetched"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found")
    })
    public ResponseEntity<ApiResponse<ResumeVersionHistoryResponse>> getOwnVersions(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ResumeVersionHistoryResponse history = resumeService.getVersionHistoryForStudent(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Resume version history fetched", history));
    }

    @GetMapping(value = "/me/versions/{versionId}/download", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: download a specific resume version owned by the student")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Resume version PDF streamed successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile or resume version not found")
    })
    public ResponseEntity<Resource> downloadOwnVersion(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long versionId
    ) {
        ResumeDownloadPayload payload = resumeService.downloadVersionForStudent(principal.getId(), versionId);
        return toDownloadResponse(payload);
    }

    @DeleteMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student: delete current active resume")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Active resume deleted successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile or active resume not found")
    })
    public ResponseEntity<ApiResponse<Void>> deleteCurrentResume(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        resumeService.deleteCurrentResumeForStudent(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Active resume deleted successfully", null));
    }

    @GetMapping("/students/{studentId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: fetch a student's current active resume metadata")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Student active resume fetched"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied or student outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student or active resume not found")
    })
    public ResponseEntity<ApiResponse<ResumeResponse>> getStudentCurrentResume(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long studentId
    ) {
        ResumeResponse resume = resumeService.getCurrentResumeByStudentId(principal.getId(), studentId);
        return ResponseEntity.ok(ApiResponse.ok("Student active resume fetched", resume));
    }

    @GetMapping("/students/{studentId}/versions")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: fetch a student's resume version history")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Student resume version history fetched"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied or student outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student not found")
    })
    public ResponseEntity<ApiResponse<ResumeVersionHistoryResponse>> getStudentVersionHistory(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long studentId
    ) {
        ResumeVersionHistoryResponse history = resumeService.getVersionHistoryByStudentId(principal.getId(), studentId);
        return ResponseEntity.ok(ApiResponse.ok("Student resume version history fetched", history));
    }

    @GetMapping(value = "/students/{studentId}/download", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: download a student's current active resume PDF")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Student active resume PDF streamed successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied or student outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student or active resume not found")
    })
    public ResponseEntity<Resource> downloadStudentCurrentResume(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long studentId
    ) {
        ResumeDownloadPayload payload = resumeService.downloadCurrentResumeByStudentId(principal.getId(), studentId);
        return toDownloadResponse(payload);
    }

    @GetMapping(value = "/students/{studentId}/versions/{versionId}/download", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: download a specific resume version belonging to a student")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Student resume version PDF streamed successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Access denied or student outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student or resume version not found")
    })
    public ResponseEntity<Resource> downloadStudentVersion(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long studentId,
            @PathVariable Long versionId
    ) {
        ResumeDownloadPayload payload = resumeService.downloadVersionByStudentId(
                principal.getId(), studentId, versionId
        );
        return toDownloadResponse(payload);
    }

    @DeleteMapping("/students/{studentId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: delete all resume versions belonging to a student")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Student resumes deleted successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student not found")
    })
    public ResponseEntity<ApiResponse<Void>> deleteStudentResumes(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long studentId
    ) {
        resumeService.deleteAllResumesByStudentId(principal.getId(), studentId);
        return ResponseEntity.ok(ApiResponse.ok("Student resumes deleted successfully", null));
    }

    private ResponseEntity<Resource> toDownloadResponse(ResumeDownloadPayload payload) {
        return PdfFileSupport.toDownloadResponse(
                payload.resource(), payload.originalFilename(), payload.fileSize()
        );
    }
}
