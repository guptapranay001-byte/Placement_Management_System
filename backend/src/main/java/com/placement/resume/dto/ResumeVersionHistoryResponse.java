package com.placement.resume.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/**
 * Ordered version history summary for a student's resumes.
 */
@Getter
@Builder
public class ResumeVersionHistoryResponse {

    private final Long studentId;
    private final Integer activeVersionNumber;
    private final int totalVersions;
    private final List<ResumeResponse> versions;
}
