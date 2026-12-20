package com.placement.dashboard.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Builder
public class PackageAnalyticsResponse {

    private final long placedStudentsWithPackageCount;
    private final long acceptedOffersCount;
    private final BigDecimal highestCtcLpa;
    private final BigDecimal lowestCtcLpa;
    private final BigDecimal averageCtcLpa;
    private final BigDecimal medianCtcLpa;
    private final List<CtcRangeBucket> ctcDistribution;

    @Getter
    @Builder
    public static class CtcRangeBucket {
        private final String rangeLabel;
        private final long count;
    }
}
