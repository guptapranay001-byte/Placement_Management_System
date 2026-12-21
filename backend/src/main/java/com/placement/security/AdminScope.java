package com.placement.security;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.UserRole;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Immutable authorization scope resolved fresh from persistent user state for an authenticated Admin.
 */
public record AdminScope(
        Long userId,
        UserRole role,
        DepartmentBranch assignedBranch
) {

    public AdminScope {
        if (userId == null) {
            throw new IllegalArgumentException("Admin userId is required");
        }
        if (role == null || !role.isAdmin()) {
            throw new IllegalArgumentException("AdminScope requires SUPER_ADMIN or BRANCH_ADMIN role");
        }
        if (role == UserRole.BRANCH_ADMIN && assignedBranch == null) {
            throw new IllegalArgumentException("BRANCH_ADMIN scope requires a valid assigned branch");
        }
        if (role == UserRole.SUPER_ADMIN && assignedBranch != null) {
            throw new IllegalArgumentException("SUPER_ADMIN scope must not have a branch restriction");
        }
    }

    public boolean isSuperAdmin() {
        return role == UserRole.SUPER_ADMIN;
    }

    public boolean isBranchAdmin() {
        return role == UserRole.BRANCH_ADMIN;
    }

    public Set<DepartmentBranch> allowedBranches() {
        if (isSuperAdmin()) {
            return Collections.unmodifiableSet(EnumSet.allOf(DepartmentBranch.class));
        }
        return Set.of(assignedBranch);
    }

    public Set<String> allowedBranchCodes() {
        return allowedBranches().stream()
                .map(DepartmentBranch::getCode)
                .collect(Collectors.toUnmodifiableSet());
    }

    public boolean canAccessBranch(DepartmentBranch branch) {
        if (isSuperAdmin()) {
            return true;
        }
        return branch != null && branch == assignedBranch;
    }

    public boolean canAccessBranch(String rawBranch) {
        if (isSuperAdmin()) {
            return true;
        }
        return DepartmentBranch.fromCode(rawBranch)
                .map(assignedBranch::equals)
                .orElse(false);
    }

    public boolean canAccessDriveBranches(Collection<String> eligibleBranches) {
        if (isSuperAdmin()) {
            return true;
        }
        if (eligibleBranches == null || eligibleBranches.isEmpty()) {
            return false;
        }
        return eligibleBranches.stream()
                .map(DepartmentBranch::fromCode)
                .flatMap(Optional::stream)
                .anyMatch(assignedBranch::equals);
    }
}
