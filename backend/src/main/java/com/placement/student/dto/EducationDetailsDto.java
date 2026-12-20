package com.placement.student.dto;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
public class EducationDetailsDto {

    @Size(max = 200, message = "10th school name must not exceed 200 characters")
    private String tenthSchool;

    @Size(max = 100, message = "10th board must not exceed 100 characters")
    private String tenthBoard;

    @Min(value = 1990, message = "10th passing year must be at least 1990")
    @Max(value = 2100, message = "10th passing year must not exceed 2100")
    private Integer tenthPassingYear;

    @DecimalMin(value = "0.00", message = "10th percentage must be at least 0.00")
    @DecimalMax(value = "100.00", message = "10th percentage must not exceed 100.00")
    private BigDecimal tenthPercentage;

    @Size(max = 200, message = "12th school name must not exceed 200 characters")
    private String twelfthSchool;

    @Size(max = 100, message = "12th board must not exceed 100 characters")
    private String twelfthBoard;

    @Min(value = 1990, message = "12th passing year must be at least 1990")
    @Max(value = 2100, message = "12th passing year must not exceed 2100")
    private Integer twelfthPassingYear;

    @DecimalMin(value = "0.00", message = "12th percentage must be at least 0.00")
    @DecimalMax(value = "100.00", message = "12th percentage must not exceed 100.00")
    private BigDecimal twelfthPercentage;

    @Size(max = 200, message = "Diploma institution must not exceed 200 characters")
    private String diplomaInstitution;

    @Size(max = 100, message = "Diploma branch must not exceed 100 characters")
    private String diplomaBranch;

    @Min(value = 1990, message = "Diploma passing year must be at least 1990")
    @Max(value = 2100, message = "Diploma passing year must not exceed 2100")
    private Integer diplomaPassingYear;

    @DecimalMin(value = "0.00", message = "Diploma percentage must be at least 0.00")
    @DecimalMax(value = "100.00", message = "Diploma percentage must not exceed 100.00")
    private BigDecimal diplomaPercentage;

    @DecimalMin(value = "0.00", message = "Total credits cannot be negative")
    @DecimalMax(value = "1000.00", message = "Total credits must not exceed 1000.00")
    private BigDecimal totalCredits;

    @Min(value = 0, message = "Gap years cannot be negative")
    @Max(value = 10, message = "Gap years must not exceed 10")
    private Integer gapYears = 0;

    @Size(max = 1000, message = "Achievements must not exceed 1000 characters")
    private String achievements;
}
