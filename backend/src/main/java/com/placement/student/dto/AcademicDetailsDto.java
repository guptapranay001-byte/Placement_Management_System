package com.placement.student.dto;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
public class AcademicDetailsDto {

    @NotBlank(message = "College name is required")
    @Size(max = 200, message = "College name must not exceed 200 characters")
    private String collegeName;

    @NotBlank(message = "Course is required")
    @Size(max = 80, message = "Course must not exceed 80 characters")
    private String course;

    @Size(max = 100, message = "Branch must not exceed 100 characters")
    private String branch;

    @NotBlank(message = "Enrollment number is required")
    @Size(max = 60, message = "Enrollment number must not exceed 60 characters")
    private String enrollmentNumber;

    @NotNull(message = "Current semester is required")
    @Min(value = 1, message = "Current semester must be at least 1")
    @Max(value = 12, message = "Current semester must not exceed 12")
    private Integer currentSemester;

    @NotNull(message = "Graduation year is required")
    @Min(value = 2000, message = "Graduation year must be at least 2000")
    @Max(value = 2100, message = "Graduation year must not exceed 2100")
    private Integer graduationYear;

    @NotNull(message = "CGPA is required")
    @DecimalMin(value = "0.00", message = "CGPA must be at least 0.00")
    @DecimalMax(value = "10.00", message = "CGPA must not exceed 10.00")
    private BigDecimal cgpa;

    @NotNull(message = "Active backlogs count is required")
    @Min(value = 0, message = "Active backlogs cannot be negative")
    @Max(value = 50, message = "Active backlogs must not exceed 50")
    private Integer activeBacklogs;

    @Min(value = 0, message = "Total backlogs cannot be negative")
    @Max(value = 100, message = "Total backlogs must not exceed 100")
    private Integer totalBacklogs = 0;
}
