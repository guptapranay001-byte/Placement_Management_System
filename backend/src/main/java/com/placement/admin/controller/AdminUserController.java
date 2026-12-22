package com.placement.admin.controller;

import com.placement.admin.dto.*;
import com.placement.admin.service.AdminUserService;
import com.placement.auth.entity.UserRole;
import com.placement.common.response.ApiResponse;
import com.placement.common.response.PagedResponse;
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
 * Super-Admin-only endpoints for creating and administering BRANCH_ADMIN accounts.
 */
@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Admin Management", description = "SUPER_ADMIN endpoints for managing BRANCH_ADMIN accounts")
public class AdminUserController {

    private final AdminUserService adminUserService;

    @PostMapping("/branch-admins")
    @Operation(summary = "Super Admin: create a department BRANCH_ADMIN account")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Branch admin created successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or invalid department branch"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Email already registered")
    })
    public ResponseEntity<ApiResponse<AdminUserResponse>> createBranchAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateBranchAdminRequest request
    ) {
        AdminUserResponse created = adminUserService.createBranchAdmin(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Branch admin created successfully", created));
    }

    @GetMapping
    @Operation(summary = "Super Admin: list admin accounts with pagination and optional filters")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Admin accounts fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Invalid filter or sort parameter"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required")
    })
    public ResponseEntity<ApiResponse<PagedResponse<AdminUserResponse>>> listAdminUsers(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) UserRole role,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(required = false) String search,
            @ParameterObject
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        PagedResponse<AdminUserResponse> admins = adminUserService.listAdminUsers(
                principal.getId(), role, branch, enabled, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Admin accounts fetched successfully", admins));
    }

    @GetMapping("/{userId}")
    @Operation(summary = "Super Admin: fetch an admin account by ID")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Admin account fetched successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Admin account not found")
    })
    public ResponseEntity<ApiResponse<AdminUserResponse>> getAdminUserById(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long userId
    ) {
        AdminUserResponse admin = adminUserService.getAdminUserById(principal.getId(), userId);
        return ResponseEntity.ok(ApiResponse.ok("Admin account fetched successfully", admin));
    }

    @PutMapping("/{userId}")
    @Operation(summary = "Super Admin: update a BRANCH_ADMIN account's profile and branch assignment")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Branch admin updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required, role escalation disallowed, or target account is not a BRANCH_ADMIN"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Admin account not found"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Email already registered")
    })
    public ResponseEntity<ApiResponse<AdminUserResponse>> updateBranchAdmin(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long userId,
            @Valid @RequestBody UpdateBranchAdminRequest request
    ) {
        AdminUserResponse updated = adminUserService.updateBranchAdmin(principal.getId(), userId, request);
        return ResponseEntity.ok(ApiResponse.ok("Branch admin updated successfully", updated));
    }

    @PatchMapping("/{userId}/branch")
    @Operation(summary = "Super Admin: reassign a BRANCH_ADMIN account's department branch")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Branch admin department updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed or invalid branch"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required or target account is a SUPER_ADMIN"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Admin account not found")
    })
    public ResponseEntity<ApiResponse<AdminUserResponse>> changeBranch(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long userId,
            @Valid @RequestBody UpdateBranchAdminBranchRequest request
    ) {
        AdminUserResponse updated = adminUserService.changeBranch(principal.getId(), userId, request);
        return ResponseEntity.ok(ApiResponse.ok("Branch admin department updated successfully", updated));
    }

    @PatchMapping("/{userId}/status")
    @Operation(summary = "Super Admin: enable or disable an admin account")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Admin account status updated successfully"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Validation failed"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Unauthorized"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "Super Admin access required, self-disable disallowed, or cannot disable the last enabled SUPER_ADMIN"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "Admin account not found")
    })
    public ResponseEntity<ApiResponse<AdminUserResponse>> updateStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long userId,
            @Valid @RequestBody UpdateAdminStatusRequest request
    ) {
        AdminUserResponse updated = adminUserService.updateStatus(principal.getId(), userId, request);
        return ResponseEntity.ok(ApiResponse.ok("Admin account status updated successfully", updated));
    }
}
