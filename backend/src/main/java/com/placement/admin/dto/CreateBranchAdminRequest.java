package com.placement.admin.dto;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Request payload for SUPER_ADMIN creation of a department BRANCH_ADMIN account.
 */
@Getter
@Setter
@NoArgsConstructor
public class CreateBranchAdminRequest {

    @NotBlank(message = "Full name is required")
    @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters")
    private String fullName;

    @NotBlank(message = "Email is required")
    @Email(message = "Email must be a valid email address")
    @Size(max = 255, message = "Email must not exceed 255 characters")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
    private String password;

    @NotNull(message = "Branch is required")
    private DepartmentBranch branch;

    /**
     * Optional field captured only to reject attempted privilege escalation; ignored as non-authoritative otherwise.
     */
    private UserRole role;

    /**
     * Non-authoritative field; server always enforces JECRC_FOUNDATION.
     */
    private String institution;
}
