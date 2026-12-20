package com.placement.company.service;

import com.placement.auth.entity.User;
import com.placement.common.util.EmailNormalizer;
import com.placement.company.dto.CompanyProfileRequest;
import com.placement.company.dto.CompanyProfileResponse;
import com.placement.company.dto.CompanySummaryResponse;
import com.placement.company.dto.RecruiterInfoDto;
import com.placement.company.entity.Company;
import com.placement.company.entity.RecruiterInfo;
import org.springframework.stereotype.Component;

/**
 * Maps between Company/Recruiter DTOs and {@link Company} entities with input normalization.
 */
@Component
public class CompanyMapper {

    public void applyProfileRequest(Company company, CompanyProfileRequest request) {
        company.setCompanyName(request.getCompanyName().trim());
        company.setIndustry(request.getIndustry().trim());
        company.setWebsite(blankToNull(request.getWebsite()));
        company.setDescription(blankToNull(request.getDescription()));
        company.setLocation(request.getLocation().trim());
        company.setCompanySize(request.getCompanySize());
        company.setContactEmail(EmailNormalizer.normalize(request.getContactEmail()));
        company.setContactNumber(blankToNull(request.getContactNumber()));
        company.setLogoUrl(blankToNull(request.getLogoUrl()));
        company.setRecruiterInfo(toRecruiterEntity(request.getRecruiterInfo()));
    }

    public RecruiterInfo toRecruiterEntity(RecruiterInfoDto dto) {
        if (dto == null) {
            return null;
        }
        return new RecruiterInfo(
                dto.getName().trim(),
                blankToNull(dto.getDesignation()),
                EmailNormalizer.normalize(dto.getEmail()),
                blankToNull(dto.getPhone()),
                blankToNull(dto.getLinkedinUrl())
        );
    }

    public CompanyProfileResponse toProfileResponse(Company company) {
        User user = company.getUser();
        return CompanyProfileResponse.builder()
                .id(company.getId())
                .userId(user.getId())
                .accountFullName(user.getFullName())
                .accountEmail(user.getEmail())
                .accountEnabled(user.isEnabled())
                .companyName(company.getCompanyName())
                .industry(company.getIndustry())
                .website(company.getWebsite())
                .description(company.getDescription())
                .location(company.getLocation())
                .companySize(company.getCompanySize())
                .contactEmail(company.getContactEmail())
                .contactNumber(company.getContactNumber())
                .logoUrl(company.getLogoUrl())
                .recruiterInfo(toRecruiterDto(company.getRecruiterInfo()))
                .verificationStatus(company.getVerificationStatus())
                .verificationRemarks(company.getVerificationRemarks())
                .verifiedAt(company.getVerifiedAt())
                .verifiedByUserId(company.getVerifiedByUserId())
                .createdAt(company.getCreatedAt())
                .updatedAt(company.getUpdatedAt())
                .build();
    }

    public CompanySummaryResponse toSummaryResponse(Company company) {
        RecruiterInfo recruiter = company.getRecruiterInfo();
        return CompanySummaryResponse.builder()
                .id(company.getId())
                .userId(company.getUser().getId())
                .accountEnabled(company.getUser().isEnabled())
                .companyName(company.getCompanyName())
                .industry(company.getIndustry())
                .location(company.getLocation())
                .companySize(company.getCompanySize())
                .contactEmail(company.getContactEmail())
                .logoUrl(company.getLogoUrl())
                .recruiterName(recruiter != null ? recruiter.getName() : null)
                .recruiterEmail(recruiter != null ? recruiter.getEmail() : null)
                .verificationStatus(company.getVerificationStatus())
                .updatedAt(company.getUpdatedAt())
                .build();
    }

    private RecruiterInfoDto toRecruiterDto(RecruiterInfo entity) {
        if (entity == null) {
            return null;
        }
        RecruiterInfoDto dto = new RecruiterInfoDto();
        dto.setName(entity.getName());
        dto.setDesignation(entity.getDesignation());
        dto.setEmail(entity.getEmail());
        dto.setPhone(entity.getPhone());
        dto.setLinkedinUrl(entity.getLinkedinUrl());
        return dto;
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
