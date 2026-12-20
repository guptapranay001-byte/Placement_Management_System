package com.placement.offer.dto;

import com.placement.offer.entity.OfferStatus;
import com.placement.placement.entity.EmploymentType;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Compact offer summary for paginated student, admin, and company offer views.
 */
@Getter
@Builder
public class OfferSummaryResponse {

    private final Long id;
    private final Long applicationId;

    private final Long studentId;
    private final String studentName;
    private final String studentEmail;
    private final String enrollmentNumber;

    private final Long driveId;
    private final Long companyId;
    private final String companyName;

    private final String jobTitle;
    private final EmploymentType employmentType;
    private final String workLocation;
    private final BigDecimal ctcLpa;

    private final LocalDateTime offerReleaseDate;
    private final LocalDateTime offerExpiryDate;
    private final LocalDate expectedJoiningDate;
    private final OfferStatus status;

    private final boolean offerLetterAvailable;
    private final LocalDateTime respondedAt;
}
