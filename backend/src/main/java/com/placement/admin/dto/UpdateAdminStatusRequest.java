package com.placement.admin.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class UpdateAdminStatusRequest {

    @NotNull(message = "Enabled status is required")
    private Boolean enabled;
}
