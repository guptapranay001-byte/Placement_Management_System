package com.placement.company.dto;

import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class CompanyProfileResponse {

    private final Long id;
    private final Long userId;
    private final String accountFullName;
    private final String accountEmail;
    private final boolean accountEnabled;
    private final String companyName;
    private final String industry;
    private final String website;
    private final String description;
    private final String location;
    private final CompanySize companySize;
    private final String contactEmail;
    private final String contactNumber;
    private final String logoUrl;
    private final RecruiterInfoDto recruiterInfo;
    private final CompanyVerificationStatus verificationStatus;
    private final String verificationRemarks;
    private final LocalDateTime verifiedAt;
    private final Long verifiedByUserId;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;
}
