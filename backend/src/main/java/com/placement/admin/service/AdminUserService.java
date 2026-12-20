package com.placement.admin.service;

import com.placement.admin.dto.*;
import com.placement.admin.repository.AdminUserSpecifications;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.auth.service.RefreshTokenService;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.common.response.PagedResponse;
import com.placement.common.util.EmailNormalizer;
import com.placement.security.BranchAccessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Set;

/**
 * Super-Admin-only lifecycle management for hierarchical BRANCH_ADMIN accounts.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminUserService {

    private static final int MIN_NAME_LEN = 2;
    private static final int MAX_NAME_LEN = 120;
    private static final int MIN_PASSWORD_LEN = 8;
    private static final int MAX_PASSWORD_LEN = 72;
    private static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of(
            "id",
            "fullName",
            "email",
            "role",
            "institution",
            "branch",
            "enabled",
            "emailVerified",
            "emailVerifiedAt",
            "createdAt"
    );

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final BranchAccessService branchAccessService;
    private final Clock clock;

    @Transactional
    public AdminUserResponse createBranchAdmin(Long actingUserId, CreateBranchAdminRequest request) {
        branchAccessService.requireSuperAdmin(actingUserId);

        if (request.getRole() != null && request.getRole() != UserRole.BRANCH_ADMIN) {
            throw new ForbiddenOperationException(
                    "Role escalation is not permitted; only BRANCH_ADMIN accounts can be created"
            );
        }
        if (request.getBranch() == null) {
            throw new BadRequestException("Branch assignment is required");
        }

        String trimmedFullName = normalizeAndValidateFullName(request.getFullName());
        String normalizedEmail = EmailNormalizer.normalize(request.getEmail());

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("An account with this email already exists");
        }

        User branchAdmin = new User();
        branchAdmin.setFullName(trimmedFullName);
        branchAdmin.setEmail(normalizedEmail);
        branchAdmin.setPassword(passwordEncoder.encode(request.getPassword()));
        branchAdmin.setRole(UserRole.BRANCH_ADMIN);
        branchAdmin.setInstitution(Institution.JECRC_FOUNDATION);
        branchAdmin.setBranch(request.getBranch());
        branchAdmin.setEnabled(true);
        branchAdmin.setEmailVerified(true);
        branchAdmin.setEmailVerifiedAt(LocalDateTime.now(clock));

        User saved = userRepository.save(branchAdmin);
        log.info(
                "Created BRANCH_ADMIN account userId={} branch={} by superAdminId={}",
                saved.getId(), saved.getBranch(), actingUserId
        );
        return AdminUserResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PagedResponse<AdminUserResponse> listAdminUsers(
            Long actingUserId,
            UserRole role,
            String branch,
            Boolean enabled,
            String search,
            Pageable pageable
    ) {
        branchAccessService.requireSuperAdmin(actingUserId);
        validateSort(pageable);

        if (role != null && !role.isAdmin()) {
            throw new BadRequestException("Filter role must be SUPER_ADMIN or BRANCH_ADMIN");
        }

        DepartmentBranch parsedBranch = null;
        if (branch != null && !branch.isBlank()) {
            parsedBranch = DepartmentBranch.fromCode(branch)
                    .orElseThrow(() -> new BadRequestException(
                            "Unsupported branch code '" + branch.trim()
                                    + "'. Allowed branches: " + DepartmentBranch.allowedCodesDisplay()
                    ));
        }

        Page<AdminUserResponse> page = userRepository
                .findAll(AdminUserSpecifications.filterAdmins(role, parsedBranch, enabled, search), pageable)
                .map(AdminUserResponse::from);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public AdminUserResponse getAdminUserById(Long actingUserId, Long userId) {
        branchAccessService.requireSuperAdmin(actingUserId);
        User adminUser = userRepository.findById(userId)
                .filter(user -> user.getRole() != null && user.getRole().isAdmin())
                .orElseThrow(() -> new ResourceNotFoundException("Admin user not found with id: " + userId));
        return AdminUserResponse.from(adminUser);
    }

    @Transactional
    public AdminUserResponse updateBranchAdmin(
            Long actingUserId,
            Long userId,
            UpdateBranchAdminRequest request
    ) {
        branchAccessService.requireSuperAdmin(actingUserId);

        if (request.getRole() != null && request.getRole() != UserRole.BRANCH_ADMIN) {
            throw new ForbiddenOperationException(
                    "Role escalation or role promotion is not permitted through Branch Admin updates"
            );
        }
        if (request.getBranch() == null) {
            throw new BadRequestException("Branch assignment is required");
        }

        User target = requireManagedAdminForUpdate(userId);
        if (target.getRole() != UserRole.BRANCH_ADMIN) {
            throw new ForbiddenOperationException(
                    "SUPER_ADMIN accounts cannot be edited or converted through Branch Admin management"
            );
        }

        String trimmedFullName = normalizeAndValidateFullName(request.getFullName());
        String normalizedEmail = EmailNormalizer.normalize(request.getEmail());

        if (userRepository.existsByEmailAndIdNot(normalizedEmail, userId)) {
            throw new DuplicateResourceException("An account with this email already exists");
        }

        boolean emailChanged = !Objects.equals(target.getEmail(), normalizedEmail);
        boolean branchChanged = target.getBranch() != request.getBranch();
        boolean passwordChanged = false;

        if (request.getPassword() != null) {
            String rawPassword = request.getPassword();
            if (rawPassword.isBlank()
                    || rawPassword.length() < MIN_PASSWORD_LEN
                    || rawPassword.length() > MAX_PASSWORD_LEN) {
                throw new BadRequestException("Password must be between 8 and 72 characters");
            }
            target.setPassword(passwordEncoder.encode(rawPassword));
            passwordChanged = true;
        }

        target.setFullName(trimmedFullName);
        target.setEmail(normalizedEmail);
        target.setRole(UserRole.BRANCH_ADMIN);
        target.setInstitution(Institution.JECRC_FOUNDATION);
        target.setBranch(request.getBranch());

        User saved = userRepository.save(target);

        if (branchChanged || emailChanged || passwordChanged) {
            refreshTokenService.revokeAllUserTokens(userId);
        }

        log.info(
                "Updated BRANCH_ADMIN account userId={} branch={} revokedTokens={} by superAdminId={}",
                saved.getId(), saved.getBranch(), (branchChanged || emailChanged || passwordChanged), actingUserId
        );
        return AdminUserResponse.from(saved);
    }

    @Transactional
    public AdminUserResponse changeBranch(
            Long actingUserId,
            Long userId,
            UpdateBranchAdminBranchRequest request
    ) {
        branchAccessService.requireSuperAdmin(actingUserId);

        if (request.getBranch() == null) {
            throw new BadRequestException("Branch assignment is required");
        }

        User target = requireManagedAdminForUpdate(userId);
        if (target.getRole() != UserRole.BRANCH_ADMIN) {
            throw new ForbiddenOperationException(
                    "Cannot assign a branch restriction to a SUPER_ADMIN account"
            );
        }

        boolean changed = target.getBranch() != request.getBranch();
        target.setRole(UserRole.BRANCH_ADMIN);
        target.setInstitution(Institution.JECRC_FOUNDATION);
        target.setBranch(request.getBranch());

        User saved = userRepository.save(target);
        if (changed) {
            refreshTokenService.revokeAllUserTokens(userId);
        }

        log.info(
                "Changed BRANCH_ADMIN branch userId={} branch={} changed={} by superAdminId={}",
                saved.getId(), saved.getBranch(), changed, actingUserId
        );
        return AdminUserResponse.from(saved);
    }

    @Transactional
    public AdminUserResponse updateStatus(
            Long actingUserId,
            Long userId,
            UpdateAdminStatusRequest request
    ) {
        branchAccessService.requireSuperAdmin(actingUserId);

        User target = requireManagedAdminForUpdate(userId);
        boolean nextEnabled = Boolean.TRUE.equals(request.getEnabled());

        if (!nextEnabled && Objects.equals(actingUserId, target.getId())) {
            throw new ForbiddenOperationException("You cannot disable your own admin account");
        }

        if (!nextEnabled && target.getRole() == UserRole.SUPER_ADMIN) {
            long otherEnabledSuperAdmins = userRepository.countByRoleAndEnabledTrueAndIdNot(
                    UserRole.SUPER_ADMIN, target.getId()
            );
            if (otherEnabledSuperAdmins == 0L) {
                throw new ForbiddenOperationException("Cannot disable the last enabled SUPER_ADMIN account");
            }
        }

        target.setEnabled(nextEnabled);
        User saved = userRepository.save(target);

        if (!nextEnabled) {
            refreshTokenService.revokeAllUserTokens(userId);
        }

        log.info(
                "Updated admin status userId={} role={} enabled={} by superAdminId={}",
                saved.getId(), saved.getRole(), saved.isEnabled(), actingUserId
        );
        return AdminUserResponse.from(saved);
    }

    private User requireManagedAdminForUpdate(Long userId) {
        return userRepository.findByIdForUpdate(userId)
                .filter(user -> user.getRole() != null && user.getRole().isAdmin())
                .orElseThrow(() -> new ResourceNotFoundException("Admin user not found with id: " + userId));
    }

    private String normalizeAndValidateFullName(String rawFullName) {
        String trimmed = rawFullName == null ? "" : rawFullName.trim();
        if (trimmed.length() < MIN_NAME_LEN || trimmed.length() > MAX_NAME_LEN) {
            throw new BadRequestException("Full name must be between 2 and 120 characters");
        }
        return trimmed;
    }

    private void validateSort(Pageable pageable) {
        if (pageable == null || pageable.getSort().isUnsorted()) {
            return;
        }
        for (Sort.Order order : pageable.getSort()) {
            String property = order.getProperty();
            if (!ALLOWED_SORT_PROPERTIES.contains(property)) {
                throw new BadRequestException(
                        "Unsupported sort field '" + property
                                + "'. Allowed fields: id, fullName, email, role, institution, branch, enabled, emailVerified, emailVerifiedAt, createdAt"
                );
            }
        }
    }
}
