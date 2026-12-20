package com.placement.admin.dto;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * Safe administrative user summary omitting password hashes and credentials.
 */
@Getter
@Builder
public class AdminUserResponse {

    private final Long id;
    private final String fullName;
    private final String email;
    private final UserRole role;
    private final Institution institution;
    private final DepartmentBranch branch;
    private final boolean enabled;
    private final boolean emailVerified;
    private final LocalDateTime emailVerifiedAt;
    private final LocalDateTime createdAt;

    public static AdminUserResponse from(User user) {
        return AdminUserResponse.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .role(user.getRole())
                .institution(user.getInstitution())
                .branch(user.getBranch())
                .enabled(user.isEnabled())
                .emailVerified(user.isEmailVerified())
                .emailVerifiedAt(user.getEmailVerifiedAt())
                .createdAt(user.getCreatedAt())
                .build();
    }
}
