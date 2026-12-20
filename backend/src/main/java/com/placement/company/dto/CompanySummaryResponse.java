package com.placement.company.dto;

import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class CompanySummaryResponse {

    private final Long id;
    private final Long userId;
    private final boolean accountEnabled;
    private final String companyName;
    private final String industry;
    private final String location;
    private final CompanySize companySize;
    private final String contactEmail;
    private final String logoUrl;
    private final String recruiterName;
    private final String recruiterEmail;
    private final CompanyVerificationStatus verificationStatus;
    private final LocalDateTime updatedAt;
}
