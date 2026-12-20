package com.placement.student.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/**
 * Detailed breakdown of a student's profile completeness.
 */
@Getter
@Builder
public class ProfileCompletionResponse {

    private final int completionPercentage;
    private final boolean complete;
    private final SectionCompletionDto sections;
    private final List<String> missingSections;

    @Getter
    @Builder
    public static class SectionCompletionDto {
        private final int personalInfoScore;
        private final int personalInfoMax;
        private final int academicDetailsScore;
        private final int academicDetailsMax;
        private final int educationDetailsScore;
        private final int educationDetailsMax;
        private final int skillsScore;
        private final int skillsMax;
        private final int certificationsScore;
        private final int certificationsMax;
    }
}
