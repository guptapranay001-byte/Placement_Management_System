package com.placement.placement.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/**
 * Detailed eligibility evaluation for a student against a specific placement drive.
 */
@Getter
@Builder
public class DriveEligibilityResponse {

    private final Long driveId;
    private final String jobTitle;
    private final String companyName;
    private final Long studentId;
    private final boolean eligible;
    private final boolean applicationWindowOpen;
    private final boolean verificationPassed;
    private final boolean placementStatusPassed;
    private final boolean cgpaPassed;
    private final boolean backlogsPassed;
    private final boolean branchPassed;
    private final boolean graduationYearPassed;
    private final boolean skillsPassed;
    private final List<String> matchedSkills;
    private final List<String> missingSkills;
    private final List<String> reasons;
}
