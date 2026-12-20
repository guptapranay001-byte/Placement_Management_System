package com.placement.company.dto;

import com.placement.auth.entity.User;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * Safe lightweight summary of a registered COMPANY user without an existing company profile.
 */
@Getter
@Builder
public class UnprofiledCompanyUserResponse {

    private final Long userId;
    private final String fullName;
    private final String email;
    private final boolean enabled;
    private final LocalDateTime createdAt;

    public static UnprofiledCompanyUserResponse from(User user) {
        return UnprofiledCompanyUserResponse.builder()
                .userId(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .enabled(user.isEnabled())
                .createdAt(user.getCreatedAt())
                .build();
    }
}
