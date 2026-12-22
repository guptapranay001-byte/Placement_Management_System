package com.placement.dashboard.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class ApplicationAnalyticsResponse {

    private final long totalApplications;
    private final long applied;
    private final long underReview;
    private final long shortlisted;
    private final long rejected;
    private final long selected;
    private final long withdrawn;
    private final long cancelled;
    private final List<BranchBreakdown> branchBreakdown;
    private final List<CompanyBreakdown> companyBreakdown;

    @Getter
    @Builder
    public static class BranchBreakdown {
        private final String branch;
        private final long totalApplications;
        private final long shortlisted;
        private final long selected;
        private final long rejected;
        private final long withdrawn;
        private final long cancelled;
    }

    @Getter
    @Builder
    public static class CompanyBreakdown {
        private final Long companyId;
        private final String companyName;
        private final long totalApplications;
        private final long shortlisted;
        private final long selected;
        private final long rejected;
        private final long withdrawn;
        private final long cancelled;
    }
}
