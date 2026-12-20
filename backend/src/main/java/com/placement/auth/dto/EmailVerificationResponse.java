package com.placement.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class EmailVerificationResponse {

    private final boolean verified;
    private final String email;
    private final Institution institution;
    private final DepartmentBranch branch;
}
