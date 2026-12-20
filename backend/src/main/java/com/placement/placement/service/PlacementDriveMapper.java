package com.placement.placement.service;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.common.exception.BadRequestException;
import com.placement.company.entity.Company;
import com.placement.placement.dto.PlacementDriveRequest;
import com.placement.placement.dto.PlacementDriveResponse;
import com.placement.placement.dto.PlacementDriveSummaryResponse;
import com.placement.placement.entity.PlacementDrive;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Maps between PlacementDrive DTOs and entities with normalized string collections.
 */
@Component
public class PlacementDriveMapper {

    public void applyRequest(PlacementDrive drive, Company company, PlacementDriveRequest request) {
        drive.setCompany(company);
        drive.setJobTitle(request.getJobTitle().trim());
        drive.setJobDescription(request.getJobDescription().trim());
        drive.setJobLocation(request.getJobLocation().trim());
        drive.setWorkMode(request.getWorkMode());
        drive.setEmploymentType(request.getEmploymentType());
        drive.setCtcLpa(request.getCtcLpa());
        drive.setStipendMonthly(request.getStipendMonthly());
        drive.setSalaryDetails(blankToNull(request.getSalaryDetails()));
        drive.setMinCgpa(request.getMinCgpa());
        drive.setMaxActiveBacklogs(request.getMaxActiveBacklogs());
        drive.setEligibleBranches(normalizeAndValidateEligibleBranches(request.getEligibleBranches()));
        drive.setEligibleGraduationYears(new LinkedHashSet<>(request.getEligibleGraduationYears()));
        drive.setRequiredSkills(normalizeDistinctStrings(request.getRequiredSkills()));
        drive.setVacancies(request.getVacancies());
        drive.setApplicationOpeningDate(request.getApplicationOpeningDate());
        drive.setApplicationClosingDate(request.getApplicationClosingDate());
        drive.setSelectionProcess(blankToNull(request.getSelectionProcess()));
    }

    public PlacementDriveResponse toResponse(PlacementDrive drive, LocalDateTime now) {
        Company company = drive.getCompany();
        return PlacementDriveResponse.builder()
                .id(drive.getId())
                .companyId(company.getId())
                .companyName(company.getCompanyName())
                .companyIndustry(company.getIndustry())
                .companyLogoUrl(company.getLogoUrl())
                .companyVerificationStatus(company.getVerificationStatus())
                .jobTitle(drive.getJobTitle())
                .jobDescription(drive.getJobDescription())
                .jobLocation(drive.getJobLocation())
                .workMode(drive.getWorkMode())
                .employmentType(drive.getEmploymentType())
                .ctcLpa(drive.getCtcLpa())
                .stipendMonthly(drive.getStipendMonthly())
                .salaryDetails(drive.getSalaryDetails())
                .minCgpa(drive.getMinCgpa())
                .maxActiveBacklogs(drive.getMaxActiveBacklogs())
                .eligibleBranches(new ArrayList<>(drive.getEligibleBranches()))
                .eligibleGraduationYears(new ArrayList<>(drive.getEligibleGraduationYears()))
                .requiredSkills(new ArrayList<>(drive.getRequiredSkills()))
                .vacancies(drive.getVacancies())
                .applicationOpeningDate(drive.getApplicationOpeningDate())
                .applicationClosingDate(drive.getApplicationClosingDate())
                .applicationWindowOpen(drive.isApplicationWindowOpen(now))
                .selectionProcess(drive.getSelectionProcess())
                .status(drive.getStatus())
                .createdAt(drive.getCreatedAt())
                .updatedAt(drive.getUpdatedAt())
                .build();
    }

    public PlacementDriveSummaryResponse toSummaryResponse(PlacementDrive drive, LocalDateTime now) {
        Company company = drive.getCompany();
        return PlacementDriveSummaryResponse.builder()
                .id(drive.getId())
                .companyId(company.getId())
                .companyName(company.getCompanyName())
                .companyLogoUrl(company.getLogoUrl())
                .jobTitle(drive.getJobTitle())
                .jobLocation(drive.getJobLocation())
                .workMode(drive.getWorkMode())
                .employmentType(drive.getEmploymentType())
                .ctcLpa(drive.getCtcLpa())
                .stipendMonthly(drive.getStipendMonthly())
                .minCgpa(drive.getMinCgpa())
                .maxActiveBacklogs(drive.getMaxActiveBacklogs())
                .eligibleBranches(new ArrayList<>(drive.getEligibleBranches()))
                .eligibleGraduationYears(new ArrayList<>(drive.getEligibleGraduationYears()))
                .vacancies(drive.getVacancies())
                .applicationOpeningDate(drive.getApplicationOpeningDate())
                .applicationClosingDate(drive.getApplicationClosingDate())
                .applicationWindowOpen(drive.isApplicationWindowOpen(now))
                .status(drive.getStatus())
                .updatedAt(drive.getUpdatedAt())
                .build();
    }

    private Set<String> normalizeAndValidateEligibleBranches(List<String> branches) {
        Set<String> normalized = new LinkedHashSet<>();
        if (branches == null || branches.isEmpty()) {
            throw new BadRequestException("At least one official JECRC Foundation branch is required");
        }
        for (String rawBranch : branches) {
            DepartmentBranch parsed = DepartmentBranch.fromCode(rawBranch)
                    .orElseThrow(() -> new BadRequestException(
                            "Unsupported branch code '" + (rawBranch == null ? "" : rawBranch.trim())
                                    + "'. Allowed JECRC Foundation branches: CSE, IT, CSAI, ME, CE, EE, AIDS, ECE"
                    ));
            normalized.add(parsed.getCode());
        }
        return normalized;
    }

    private Set<String> normalizeDistinctStrings(List<String> values) {
        Set<String> normalized = new LinkedHashSet<>();
        Set<String> seenLower = new HashSet<>();
        if (values == null) {
            return normalized;
        }
        for (String value : values) {
            if (value == null || value.isBlank()) {
                continue;
            }
            String trimmed = value.trim();
            if (seenLower.add(trimmed.toLowerCase(Locale.ROOT))) {
                normalized.add(trimmed);
            }
        }
        return normalized;
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
