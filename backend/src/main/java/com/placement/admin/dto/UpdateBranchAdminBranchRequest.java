package com.placement.admin.dto;

import com.placement.auth.entity.DepartmentBranch;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class UpdateBranchAdminBranchRequest {

    @NotNull(message = "Branch is required")
    private DepartmentBranch branch;
}
