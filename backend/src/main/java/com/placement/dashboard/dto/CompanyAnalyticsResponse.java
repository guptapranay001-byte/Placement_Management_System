package com.placement.dashboard.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@Builder
public class CompanyAnalyticsResponse {

    private final Long companyId;
    private final String companyName;
    private final long applicationsReceived;
    private final long shortlistedCandidates;
    private final long selectedCandidates;
    private final long offersIssued;
    private final long offersAccepted;
    private final BigDecimal hiringConversionRate;
}
