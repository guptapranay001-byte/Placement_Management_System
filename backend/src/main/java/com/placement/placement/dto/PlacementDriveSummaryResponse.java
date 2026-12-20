package com.placement.placement.dto;

import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.WorkMode;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder
public class PlacementDriveSummaryResponse {

    private final Long id;
    private final Long companyId;
    private final String companyName;
    private final String companyLogoUrl;
    private final String jobTitle;
    private final String jobLocation;
    private final WorkMode workMode;
    private final EmploymentType employmentType;
    private final BigDecimal ctcLpa;
    private final BigDecimal stipendMonthly;
    private final BigDecimal minCgpa;
    private final Integer maxActiveBacklogs;
    private final List<String> eligibleBranches;
    private final List<Integer> eligibleGraduationYears;
    private final Integer vacancies;
    private final LocalDateTime applicationOpeningDate;
    private final LocalDateTime applicationClosingDate;
    private final boolean applicationWindowOpen;
    private final DriveStatus status;
    private final LocalDateTime updatedAt;
}
