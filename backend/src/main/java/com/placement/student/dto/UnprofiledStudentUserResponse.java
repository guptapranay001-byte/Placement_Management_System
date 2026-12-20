package com.placement.student.dto;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * Safe lightweight summary of a registered STUDENT user who does not yet have a student profile.
 */
@Getter
@Builder
public class UnprofiledStudentUserResponse {

    private final Long userId;
    private final String fullName;
    private final String email;
    private final Institution institution;
    private final DepartmentBranch branch;
    private final LocalDateTime createdAt;

    public static UnprofiledStudentUserResponse from(User user) {
        return UnprofiledStudentUserResponse.builder()
                .userId(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .institution(user.getInstitution())
                .branch(user.getBranch())
                .createdAt(user.getCreatedAt())
                .build();
    }
}
