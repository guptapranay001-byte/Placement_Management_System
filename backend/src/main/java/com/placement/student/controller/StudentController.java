package com.placement.student.controller;

import com.placement.common.response.ApiResponse;
import com.placement.common.response.PagedResponse;
import com.placement.security.UserPrincipal;
import com.placement.student.dto.*;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.service.StudentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

/**
 * REST endpoints for student self-service profile management and admin student moderation.
 */
@Validated
@RestController
@RequestMapping("/api/v1/students")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Students", description = "Student profile creation, updates, completion tracking, and admin management")
public class StudentController {

    private final StudentService studentService;

    @PostMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Create the authenticated student's profile")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Student profile created successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Student profile or enrollment number already exists")
    })
    public ResponseEntity<ApiResponse<StudentProfileResponse>> createOwnProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody StudentProfileRequest request
    ) {
        StudentProfileResponse created = studentService.createOwnProfile(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Student profile created successfully", created));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Retrieve the authenticated student's profile")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Student profile fetched"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found")
    })
    public ResponseEntity<ApiResponse<StudentProfileResponse>> getOwnProfile(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        StudentProfileResponse profile = studentService.getOwnProfile(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Student profile fetched", profile));
    }

    @PutMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Update the authenticated student's profile")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Student profile updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Enrollment number conflict")
    })
    public ResponseEntity<ApiResponse<StudentProfileResponse>> updateOwnProfile(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody StudentProfileRequest request
    ) {
        StudentProfileResponse updated = studentService.updateOwnProfile(principal.getId(), request);
        return ResponseEntity.ok(ApiResponse.ok("Student profile updated successfully", updated));
    }

    @PatchMapping("/me/skills")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Update the authenticated student's skills")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Student skills updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found")
    })
    public ResponseEntity<ApiResponse<StudentProfileResponse>> updateOwnSkills(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody UpdateSkillsRequest request
    ) {
        StudentProfileResponse updated = studentService.updateOwnSkills(principal.getId(), request);
        return ResponseEntity.ok(ApiResponse.ok("Student skills updated successfully", updated));
    }

    @PatchMapping("/me/certifications")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Update the authenticated student's certifications")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Student certifications updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or invalid certification URL"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found")
    })
    public ResponseEntity<ApiResponse<StudentProfileResponse>> updateOwnCertifications(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody UpdateCertificationsRequest request
    ) {
        StudentProfileResponse updated = studentService.updateOwnCertifications(principal.getId(), request);
        return ResponseEntity.ok(ApiResponse.ok("Student certifications updated successfully", updated));
    }

    @GetMapping("/me/completion")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Retrieve profile completion breakdown for the authenticated student")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Profile completion calculated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Student access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found")
    })
    public ResponseEntity<ApiResponse<ProfileCompletionResponse>> getOwnCompletion(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ProfileCompletionResponse completion = studentService.getOwnProfileCompletion(principal.getId());
        return ResponseEntity.ok(ApiResponse.ok("Profile completion calculated", completion));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: create a student profile linked to an existing STUDENT user")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Student record created successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or student outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Target student user not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Student profile or enrollment number already exists")
    })
    public ResponseEntity<ApiResponse<StudentProfileResponse>> createStudentByAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody AdminCreateStudentRequest request
    ) {
        StudentProfileResponse created = studentService.createProfileByAdmin(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Student record created successfully", created));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: list and filter student records with pagination")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Students fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or unauthorized branch access")
    })
    public ResponseEntity<ApiResponse<PagedResponse<StudentSummaryResponse>>> listStudents(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false)
            @Min(value = 2000, message = "Graduation year must be at least 2000")
            @Max(value = 2100, message = "Graduation year must not exceed 2100")
            Integer graduationYear,
            @RequestParam(required = false)
            @DecimalMin(value = "0.00", message = "Minimum CGPA must be at least 0.00")
            @DecimalMax(value = "10.00", message = "Minimum CGPA must not exceed 10.00")
            BigDecimal minCgpa,
            @RequestParam(required = false)
            @Min(value = 0, message = "Maximum backlogs cannot be negative")
            @Max(value = 50, message = "Maximum backlogs must not exceed 50")
            Integer maxBacklogs,
            @RequestParam(required = false) VerificationStatus verificationStatus,
            @RequestParam(required = false) PlacementStatus placementStatus,
            @RequestParam(required = false) String search,
            @ParameterObject
            @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<StudentSummaryResponse> students = studentService.listStudents(
                principal.getId(),
                branch,
                graduationYear,
                minCgpa,
                maxBacklogs,
                verificationStatus,
                placementStatus,
                search,
                pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Students fetched successfully", students));
    }

    @GetMapping("/unprofiled-users")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: list registered STUDENT users who do not yet have a student profile")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Unprofiled student users fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or unauthorized branch access")
    })
    public ResponseEntity<ApiResponse<PagedResponse<UnprofiledStudentUserResponse>>> listUnprofiledStudentUsers(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) String search,
            @ParameterObject
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<UnprofiledStudentUserResponse> users = studentService.listUnprofiledStudentUsers(
                principal.getId(),
                branch,
                search,
                pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Unprofiled student users fetched successfully", users));
    }

    @GetMapping("/{studentId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: fetch full student profile by student ID")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Student record fetched"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or student outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found")
    })
    public ResponseEntity<ApiResponse<StudentProfileResponse>> getStudentById(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long studentId
    ) {
        StudentProfileResponse profile = studentService.getStudentById(principal.getId(), studentId);
        return ResponseEntity.ok(ApiResponse.ok("Student record fetched", profile));
    }

    @PutMapping("/{studentId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: update a student's profile and academic records")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Student record updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or student outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Enrollment number conflict")
    })
    public ResponseEntity<ApiResponse<StudentProfileResponse>> updateStudentByAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long studentId,
            @Valid @RequestBody StudentProfileRequest request
    ) {
        StudentProfileResponse updated = studentService.updateStudentByAdmin(principal.getId(), studentId, request);
        return ResponseEntity.ok(ApiResponse.ok("Student record updated successfully", updated));
    }

    @PatchMapping("/{studentId}/verification")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: verify or reject a student profile")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Student verification status updated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or student outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found")
    })
    public ResponseEntity<ApiResponse<StudentProfileResponse>> updateVerificationStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long studentId,
            @Valid @RequestBody StudentVerificationRequest request
    ) {
        StudentProfileResponse updated = studentService.updateVerificationStatus(
                principal.getId(), studentId, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Student verification status updated", updated));
    }

    @PatchMapping("/{studentId}/placement-status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'BRANCH_ADMIN')")
    @Operation(summary = "Admin: update a student's placement status")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Student placement status updated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Admin access required or student outside branch scope"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found")
    })
    public ResponseEntity<ApiResponse<StudentProfileResponse>> updatePlacementStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long studentId,
            @Valid @RequestBody StudentPlacementStatusRequest request
    ) {
        StudentProfileResponse updated = studentService.updatePlacementStatus(
                principal.getId(), studentId, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Student placement status updated", updated));
    }

    @DeleteMapping("/{studentId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Admin: delete a student profile record")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Student profile deleted successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Student profile not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Student has existing application history")
    })
    public ResponseEntity<ApiResponse<Void>> deleteStudent(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long studentId
    ) {
        studentService.deleteStudent(principal.getId(), studentId);
        return ResponseEntity.ok(ApiResponse.ok("Student profile deleted successfully", null));
    }
}
