package com.placement.dashboard.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class RecruitmentTrendsResponse {

    private final List<MonthlyRecruitmentTrend> monthlyTrends;

    @Getter
    @Builder
    public static class MonthlyRecruitmentTrend {
        private final int year;
        private final int month;
        private final String yearMonth;
        private final long applicationsReceived;
        private final long interviewsConducted;
        private final long offersIssued;
        private final long offersAccepted;
        private final long studentsPlaced;
    }
}
