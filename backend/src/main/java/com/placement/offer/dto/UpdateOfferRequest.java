package com.placement.offer.dto;

import com.placement.placement.entity.EmploymentType;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Request payload for creating or updating a draft placement offer.
 */
@Getter
@Setter
public class UpdateOfferRequest {

    @NotBlank(message = "Job title is required")
    @Size(min = 2, max = 200, message = "Job title must be between 2 and 200 characters")
    private String jobTitle;

    @NotNull(message = "Employment type is required")
    private EmploymentType employmentType;

    @NotBlank(message = "Work location is required")
    @Size(min = 2, max = 150, message = "Work location must be between 2 and 150 characters")
    private String workLocation;

    @NotNull(message = "CTC (LPA) is required")
    @DecimalMin(value = "0.01", message = "CTC (LPA) must be positive")
    @Digits(integer = 8, fraction = 2, message = "CTC (LPA) must have at most 8 integer and 2 decimal digits")
    private BigDecimal ctcLpa;

    @DecimalMin(value = "0.00", message = "Base salary must not be negative")
    @Digits(integer = 10, fraction = 2, message = "Base salary must have at most 10 integer and 2 decimal digits")
    private BigDecimal baseSalary;

    @DecimalMin(value = "0.00", message = "Joining bonus must not be negative")
    @Digits(integer = 10, fraction = 2, message = "Joining bonus must have at most 10 integer and 2 decimal digits")
    private BigDecimal joiningBonus;

    @DecimalMin(value = "0.00", message = "Performance bonus must not be negative")
    @Digits(integer = 10, fraction = 2, message = "Performance bonus must have at most 10 integer and 2 decimal digits")
    private BigDecimal performanceBonus;

    @Size(max = 1000, message = "Other compensation details must not exceed 1000 characters")
    private String otherCompensationDetails;

    private LocalDateTime offerReleaseDate;

    @NotNull(message = "Offer expiry date is required")
    private LocalDateTime offerExpiryDate;

    @NotNull(message = "Expected joining date is required")
    private LocalDate expectedJoiningDate;

    @Size(max = 1000, message = "Recruiter remarks must not exceed 1000 characters")
    private String recruiterRemarks;
}
