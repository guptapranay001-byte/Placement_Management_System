package com.placement.offer.dto;

import com.placement.offer.entity.OfferStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.student.entity.PlacementStatus;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Full public-safe offer details (internal storage filenames and keys are never exposed).
 */
@Getter
@Builder
public class OfferResponse {

    private final Long id;
    private final Long applicationId;

    private final Long studentId;
    private final String studentName;
    private final String studentEmail;
    private final String enrollmentNumber;
    private final PlacementStatus studentPlacementStatus;

    private final Long driveId;
    private final Long companyId;
    private final String companyName;

    private final String jobTitle;
    private final EmploymentType employmentType;
    private final String workLocation;

    private final BigDecimal ctcLpa;
    private final BigDecimal baseSalary;
    private final BigDecimal joiningBonus;
    private final BigDecimal performanceBonus;
    private final String otherCompensationDetails;

    private final LocalDateTime offerReleaseDate;
    private final LocalDateTime offerExpiryDate;
    private final LocalDate expectedJoiningDate;
    private final OfferStatus status;

    private final boolean offerLetterAvailable;
    private final String offerLetterOriginalFilename;
    private final Long offerLetterFileSize;

    private final String recruiterRemarks;
    private final String studentResponseRemarks;
    private final LocalDateTime respondedAt;
    private final LocalDateTime withdrawnAt;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;
}
