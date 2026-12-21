package com.placement.admin.dto;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Request payload for SUPER_ADMIN updates to a BRANCH_ADMIN account.
 */
@Getter
@Setter
@NoArgsConstructor
public class UpdateBranchAdminRequest {

    @NotBlank(message = "Full name is required")
    @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters")
    private String fullName;

    @NotBlank(message = "Email is required")
    @Email(message = "Email must be a valid email address")
    @Size(max = 255, message = "Email must not exceed 255 characters")
    private String email;

    @NotNull(message = "Branch is required")
    private DepartmentBranch branch;

    @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
    @Pattern(regexp = "(?s).*\\S.*", message = "Password must not be blank or whitespace-only")
    private String password;

    /**
     * Optional field captured only to block role-escalation attempts.
     */
    private UserRole role;

    /**
     * Non-authoritative field; server always preserves JECRC_FOUNDATION for BRANCH_ADMIN.
     */
    private String institution;
}
