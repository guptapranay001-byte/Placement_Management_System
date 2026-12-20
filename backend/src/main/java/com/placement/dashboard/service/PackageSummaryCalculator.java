package com.placement.dashboard.service;

import com.placement.dashboard.dto.PackageAnalyticsResponse.CtcRangeBucket;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Shared financial and percentage calculation helper used consistently across dashboards and analytics.
 */
final class PackageSummaryCalculator {

    private static final BigDecimal ZERO_TWO_DECIMALS = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal BAND_5 = new BigDecimal("5.00");
    private static final BigDecimal BAND_10 = new BigDecimal("10.00");
    private static final BigDecimal BAND_15 = new BigDecimal("15.00");
    private static final BigDecimal BAND_20 = new BigDecimal("20.00");

    private PackageSummaryCalculator() {
    }

    static BigDecimal calculatePercentage(long numerator, long denominator) {
        if (numerator <= 0 || denominator <= 0) {
            return ZERO_TWO_DECIMALS;
        }
        return BigDecimal.valueOf(numerator)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
    }

    static PackageStats summarizeAscending(List<BigDecimal> sortedPackages) {
        if (sortedPackages == null || sortedPackages.isEmpty()) {
            return new PackageStats(
                    ZERO_TWO_DECIMALS,
                    ZERO_TWO_DECIMALS,
                    ZERO_TWO_DECIMALS,
                    ZERO_TWO_DECIMALS,
                    buildBuckets(0, 0, 0, 0, 0)
            );
        }

        int n = sortedPackages.size();
        BigDecimal lowest = sortedPackages.getFirst().setScale(2, RoundingMode.HALF_UP);
        BigDecimal highest = sortedPackages.getLast().setScale(2, RoundingMode.HALF_UP);

        BigDecimal sum = BigDecimal.ZERO;
        long below5 = 0;
        long band5To10 = 0;
        long band10To15 = 0;
        long band15To20 = 0;
        long band20Plus = 0;

        for (BigDecimal ctc : sortedPackages) {
            sum = sum.add(ctc);
            if (ctc.compareTo(BAND_5) < 0) {
                below5++;
            } else if (ctc.compareTo(BAND_10) < 0) {
                band5To10++;
            } else if (ctc.compareTo(BAND_15) < 0) {
                band10To15++;
            } else if (ctc.compareTo(BAND_20) < 0) {
                band15To20++;
            } else {
                band20Plus++;
            }
        }

        BigDecimal average = sum.divide(BigDecimal.valueOf(n), 2, RoundingMode.HALF_UP);
        BigDecimal median;
        if (n % 2 == 1) {
            median = sortedPackages.get(n / 2).setScale(2, RoundingMode.HALF_UP);
        } else {
            BigDecimal left = sortedPackages.get((n / 2) - 1);
            BigDecimal right = sortedPackages.get(n / 2);
            median = left.add(right).divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
        }

        return new PackageStats(
                average,
                highest,
                lowest,
                median,
                buildBuckets(below5, band5To10, band10To15, band15To20, band20Plus)
        );
    }

    private static List<CtcRangeBucket> buildBuckets(
            long below5,
            long band5To10,
            long band10To15,
            long band15To20,
            long band20Plus
    ) {
        return List.of(
                CtcRangeBucket.builder().rangeLabel("< 5 LPA").count(below5).build(),
                CtcRangeBucket.builder().rangeLabel("5 - 10 LPA").count(band5To10).build(),
                CtcRangeBucket.builder().rangeLabel("10 - 15 LPA").count(band10To15).build(),
                CtcRangeBucket.builder().rangeLabel("15 - 20 LPA").count(band15To20).build(),
                CtcRangeBucket.builder().rangeLabel("20+ LPA").count(band20Plus).build()
        );
    }

    record PackageStats(
            BigDecimal average,
            BigDecimal highest,
            BigDecimal lowest,
            BigDecimal median,
            List<CtcRangeBucket> buckets
    ) {
    }
}
