package com.placement.auth.dto;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * Public-safe user projection exposed in authentication and profile responses.
 */
@Getter
@Builder
public class UserSummaryResponse {

    private final Long id;
    private final String fullName;
    private final String email;
    private final UserRole role;
    private final Institution institution;
    private final DepartmentBranch branch;
    private final boolean enabled;
    private final boolean emailVerified;
    private final LocalDateTime createdAt;

    public static UserSummaryResponse from(User user) {
        return UserSummaryResponse.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .role(user.getRole())
                .institution(user.getInstitution())
                .branch(user.getBranch())
                .enabled(user.isEnabled())
                .emailVerified(user.isEmailVerified())
                .createdAt(user.getCreatedAt())
                .build();
    }
}
