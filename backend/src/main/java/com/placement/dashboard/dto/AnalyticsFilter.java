package com.placement.dashboard.dto;

import java.time.LocalDateTime;

/**
 * Validated common query filter criteria for admin placement analytics endpoints.
 */
public record AnalyticsFilter(
        Integer graduationYear,
        String branch,
        Long companyId,
        Long driveId,
        LocalDateTime dateFrom,
        LocalDateTime dateTo
) {
}
