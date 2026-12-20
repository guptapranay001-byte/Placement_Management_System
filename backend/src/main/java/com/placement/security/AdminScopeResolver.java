package com.placement.security;

import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.common.exception.ForbiddenOperationException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads the acting administrator's live role and branch assignment directly from the database
 * on every invocation, failing closed for disabled, non-admin, or misconfigured accounts.
 */
@Service
@RequiredArgsConstructor
public class AdminScopeResolver {

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public AdminScope resolveCurrentAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            throw new ForbiddenOperationException("Admin authentication is required");
        }
        return resolveForUser(principal.getId());
    }

    @Transactional(readOnly = true)
    public AdminScope resolveCurrentSuperAdmin() {
        AdminScope scope = resolveCurrentAdmin();
        if (!scope.isSuperAdmin()) {
            throw new ForbiddenOperationException("Only SUPER_ADMIN is authorized to perform this operation");
        }
        return scope;
    }

    @Transactional(readOnly = true)
    public AdminScope resolveForUser(Long userId) {
        if (userId == null) {
            throw new ForbiddenOperationException("Admin authentication is required");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ForbiddenOperationException("Authenticated admin account is no longer valid"));

        if (!user.isEnabled()) {
            throw new ForbiddenOperationException("Admin account is disabled");
        }

        UserRole role = user.getRole();
        if (role == null || !role.isAdmin()) {
            throw new ForbiddenOperationException("Access denied: admin privileges are required");
        }

        if (role == UserRole.BRANCH_ADMIN && user.getBranch() == null) {
            throw new ForbiddenOperationException("Branch admin account has no valid branch assignment");
        }

        if (role == UserRole.SUPER_ADMIN && user.getBranch() != null) {
            throw new ForbiddenOperationException("Super admin account must not be restricted to a single branch");
        }

        return new AdminScope(user.getId(), role, user.getBranch());
    }
}
