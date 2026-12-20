package com.placement.security;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.ForbiddenOperationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Set;

/**
 * Centralized fail-closed branch access and query-scope enforcement service.
 */
@Service
@RequiredArgsConstructor
public class BranchAccessService {

    private final AdminScopeResolver adminScopeResolver;

    @Transactional(readOnly = true)
    public AdminScope requireAdminScope(Long actingUserId) {
        return adminScopeResolver.resolveForUser(actingUserId);
    }

    @Transactional(readOnly = true)
    public AdminScope requireCurrentAdminScope() {
        return adminScopeResolver.resolveCurrentAdmin();
    }

    @Transactional(readOnly = true)
    public AdminScope requireSuperAdmin(Long actingUserId) {
        AdminScope scope = adminScopeResolver.resolveForUser(actingUserId);
        if (!scope.isSuperAdmin()) {
            throw new ForbiddenOperationException("Only SUPER_ADMIN is authorized to perform this operation");
        }
        return scope;
    }

    @Transactional(readOnly = true)
    public AdminScope requireCurrentSuperAdmin() {
        return adminScopeResolver.resolveCurrentSuperAdmin();
    }

    @Transactional(readOnly = true)
    public DepartmentBranch requireAssignedBranch(Long actingUserId) {
        AdminScope scope = adminScopeResolver.resolveForUser(actingUserId);
        if (!scope.isBranchAdmin() || scope.assignedBranch() == null) {
            throw new ForbiddenOperationException("An active BRANCH_ADMIN account with an assigned branch is required");
        }
        return scope.assignedBranch();
    }

    /**
     * Resolves an optional query-parameter branch filter into a safe canonical branch filter:
     * SUPER_ADMIN may query any supported JECRC Foundation branch (or all when blank);
     * BRANCH_ADMIN is restricted to their assigned branch and rejected with 403 on cross-branch tampering.
     */
    public String resolveBranchFilter(AdminScope scope, String requestedBranch) {
        if (scope == null) {
            throw new ForbiddenOperationException("Admin scope is required");
        }
        boolean hasRequestedBranch = requestedBranch != null && !requestedBranch.isBlank();

        if (scope.isSuperAdmin()) {
            if (!hasRequestedBranch) {
                return null;
            }
            return DepartmentBranch.fromCode(requestedBranch)
                    .map(DepartmentBranch::getCode)
                    .orElseThrow(() -> new BadRequestException(
                            "Unsupported branch code '" + requestedBranch.trim() + "'"
                    ));
        }

        if (!hasRequestedBranch) {
            return scope.assignedBranch().getCode();
        }

        DepartmentBranch parsed = DepartmentBranch.fromCode(requestedBranch)
                .orElseThrow(() -> new ForbiddenOperationException(
                        "Access denied: requested branch is outside your assigned department scope"
                ));

        if (parsed != scope.assignedBranch()) {
            throw new ForbiddenOperationException(
                    "Access denied: you are not authorized to access branch " + parsed.getCode()
            );
        }
        return parsed.getCode();
    }

    public Set<String> allowedBranchCodes(AdminScope scope) {
        if (scope == null) {
            throw new ForbiddenOperationException("Admin scope is required");
        }
        return scope.allowedBranchCodes();
    }

    public void assertCanAccessStudentBranch(AdminScope scope, String studentBranch) {
        if (scope == null || !scope.canAccessBranch(studentBranch)) {
            throw new ForbiddenOperationException(
                    "Access denied: student does not belong to your assigned department branch"
            );
        }
    }

    public void assertCanAccessDriveBranches(AdminScope scope, Collection<String> eligibleBranches) {
        if (scope == null || !scope.canAccessDriveBranches(eligibleBranches)) {
            throw new ForbiddenOperationException(
                    "Access denied: placement drive is not eligible for your assigned department branch"
            );
        }
    }
}
