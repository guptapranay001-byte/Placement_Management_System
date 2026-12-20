package com.placement.placement.dto;

import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.WorkMode;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class PlacementDriveRequest {

    @NotNull(message = "Company ID is required")
    private Long companyId;

    @NotBlank(message = "Job title is required")
    @Size(min = 2, max = 200, message = "Job title must be between 2 and 200 characters")
    private String jobTitle;

    @NotBlank(message = "Job description is required")
    @Size(min = 10, max = 4000, message = "Job description must be between 10 and 4000 characters")
    private String jobDescription;

    @NotBlank(message = "Job location is required")
    @Size(max = 150, message = "Job location must not exceed 150 characters")
    private String jobLocation;

    @NotNull(message = "Work mode is required")
    private WorkMode workMode;

    @NotNull(message = "Employment type is required")
    private EmploymentType employmentType;

    @DecimalMin(value = "0.00", message = "CTC must be non-negative")
    @DecimalMax(value = "500.00", message = "CTC must not exceed 500.00 LPA")
    private BigDecimal ctcLpa;

    @DecimalMin(value = "0.00", message = "Monthly stipend must be non-negative")
    @DecimalMax(value = "1000000.00", message = "Monthly stipend must not exceed 1,000,000.00")
    private BigDecimal stipendMonthly;

    @Size(max = 500, message = "Salary details must not exceed 500 characters")
    private String salaryDetails;

    @NotNull(message = "Minimum CGPA is required")
    @DecimalMin(value = "0.00", message = "Minimum CGPA must be at least 0.00")
    @DecimalMax(value = "10.00", message = "Minimum CGPA must not exceed 10.00")
    private BigDecimal minCgpa;

    @NotNull(message = "Maximum active backlogs count is required")
    @Min(value = 0, message = "Maximum active backlogs cannot be negative")
    @Max(value = 50, message = "Maximum active backlogs must not exceed 50")
    private Integer maxActiveBacklogs;

    @NotEmpty(message = "At least one eligible branch is required")
    private List<@NotBlank(message = "Branch name must not be blank") @Size(max = 100, message = "Branch name must not exceed 100 characters") String> eligibleBranches = new ArrayList<>();

    @NotEmpty(message = "At least one eligible graduation year is required")
    private List<@NotNull(message = "Graduation year must not be null") @Min(value = 2000, message = "Graduation year must be at least 2000") @Max(value = 2100, message = "Graduation year must not exceed 2100") Integer> eligibleGraduationYears = new ArrayList<>();

    private List<@NotBlank(message = "Skill name must not be blank") @Size(max = 80, message = "Skill name must not exceed 80 characters") String> requiredSkills = new ArrayList<>();

    @NotNull(message = "Number of vacancies is required")
    @Min(value = 1, message = "Number of vacancies must be at least 1")
    @Max(value = 10000, message = "Number of vacancies must not exceed 10,000")
    private Integer vacancies;

    @NotNull(message = "Application opening date is required")
    private LocalDateTime applicationOpeningDate;

    @NotNull(message = "Application closing date is required")
    private LocalDateTime applicationClosingDate;

    @Size(max = 1000, message = "Selection process must not exceed 1000 characters")
    private String selectionProcess;

    private DriveStatus status;
}
