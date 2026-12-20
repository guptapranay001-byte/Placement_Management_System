package com.placement.company.service;

import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.service.UserAccountLookupService;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.common.response.PagedResponse;
import com.placement.common.util.EmailNormalizer;
import com.placement.company.dto.*;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.repository.CompanyRepository;
import com.placement.company.repository.CompanySpecifications;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Business logic for company profile creation, recruiter details, filtering, and admin verification.
 */
@Service
@RequiredArgsConstructor
public class CompanyService {

    private final CompanyRepository companyRepository;
    private final UserAccountLookupService userAccountLookupService;
    private final CompanyMapper companyMapper;

    @Transactional
    public CompanyProfileResponse createOwnProfile(Long userId, CompanyProfileRequest request) {
        User user = userAccountLookupService.getRequiredUser(userId);
        if (user.getRole() != UserRole.COMPANY) {
            throw new ForbiddenOperationException("Only users with COMPANY role can create a company profile");
        }
        return createCompanyForUser(user, request);
    }

    @Transactional
    public CompanyProfileResponse createCompanyByAdmin(AdminCreateCompanyRequest request) {
        User user = userAccountLookupService.getRequiredUser(request.getUserId());
        if (user.getRole() != UserRole.COMPANY) {
            throw new BadRequestException("Company profile can only be linked to a user with COMPANY role");
        }
        return createCompanyForUser(user, request);
    }

    @Transactional(readOnly = true)
    public CompanyProfileResponse getOwnProfile(Long userId) {
        Company company = findDetailedCompanyByUserId(userId);
        return companyMapper.toProfileResponse(company);
    }

    @Transactional
    public CompanyProfileResponse updateOwnProfile(Long userId, CompanyProfileRequest request) {
        Company company = findDetailedCompanyByUserId(userId);
        String normalizedName = request.getCompanyName().trim();
        if (companyRepository.existsByCompanyNameIgnoreCaseAndIdNot(normalizedName, company.getId())) {
            throw new DuplicateResourceException("A company profile with this name already exists");
        }

        boolean identityChanged = hasProtectedIdentityChanges(company, request);
        companyMapper.applyProfileRequest(company, request);

        if (company.getVerificationStatus() == CompanyVerificationStatus.VERIFIED && identityChanged) {
            company.setVerificationStatus(CompanyVerificationStatus.PENDING);
            company.setVerifiedAt(null);
            company.setVerifiedByUserId(null);
            company.setVerificationRemarks("Company identity details updated; awaiting re-verification");
        }

        Company saved = companyRepository.save(company);
        return companyMapper.toProfileResponse(saved);
    }

    @Transactional
    public CompanyProfileResponse updateOwnRecruiterInfo(Long userId, UpdateRecruiterInfoRequest request) {
        Company company = findDetailedCompanyByUserId(userId);
        company.setRecruiterInfo(companyMapper.toRecruiterEntity(request.getRecruiterInfo()));
        Company saved = companyRepository.save(company);
        return companyMapper.toProfileResponse(saved);
    }

    @Transactional(readOnly = true)
    public PagedResponse<CompanySummaryResponse> listCompanies(
            String industry,
            String location,
            CompanySize companySize,
            CompanyVerificationStatus verificationStatus,
            String search,
            Pageable pageable
    ) {
        Specification<Company> spec = CompanySpecifications.filterBy(
                industry, location, companySize, verificationStatus, search
        );
        Page<CompanySummaryResponse> page = companyRepository.findAll(spec, pageable)
                .map(companyMapper::toSummaryResponse);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public CompanyProfileResponse getCompanyById(Long companyId) {
        Company company = findDetailedCompanyById(companyId);
        return companyMapper.toProfileResponse(company);
    }

    @Transactional
    public CompanyProfileResponse updateCompanyByAdmin(Long companyId, CompanyProfileRequest request) {
        Company company = findDetailedCompanyById(companyId);
        String normalizedName = request.getCompanyName().trim();
        if (companyRepository.existsByCompanyNameIgnoreCaseAndIdNot(normalizedName, company.getId())) {
            throw new DuplicateResourceException("A company profile with this name already exists");
        }

        companyMapper.applyProfileRequest(company, request);
        Company saved = companyRepository.save(company);
        return companyMapper.toProfileResponse(saved);
    }

    @Transactional
    public CompanyProfileResponse updateVerificationStatus(
            Long companyId,
            Long adminUserId,
            CompanyVerificationRequest request
    ) {
        Company company = findDetailedCompanyById(companyId);
        String remarks = request.getVerificationRemarks() == null ? null : request.getVerificationRemarks().trim();

        if (request.getVerificationStatus() == CompanyVerificationStatus.REJECTED
                && (remarks == null || remarks.isBlank())) {
            throw new BadRequestException("Verification remarks are required when rejecting a company profile");
        }

        company.setVerificationStatus(request.getVerificationStatus());
        company.setVerificationRemarks(remarks);

        if (request.getVerificationStatus() == CompanyVerificationStatus.VERIFIED) {
            company.setVerifiedAt(LocalDateTime.now());
            company.setVerifiedByUserId(adminUserId);
        } else {
            company.setVerifiedAt(null);
            company.setVerifiedByUserId(null);
        }

        Company saved = companyRepository.save(company);
        return companyMapper.toProfileResponse(saved);
    }

    @Transactional
    public void deleteCompany(Long companyId) {
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Company profile not found with id: " + companyId));
        companyRepository.delete(company);
    }

    private CompanyProfileResponse createCompanyForUser(User user, CompanyProfileRequest request) {
        if (companyRepository.existsByUserId(user.getId())) {
            throw new DuplicateResourceException("Company profile already exists for this user");
        }

        String normalizedName = request.getCompanyName().trim();
        if (companyRepository.existsByCompanyNameIgnoreCase(normalizedName)) {
            throw new DuplicateResourceException("A company profile with this name already exists");
        }

        Company company = new Company();
        company.setUser(user);
        company.setVerificationStatus(CompanyVerificationStatus.PENDING);
        companyMapper.applyProfileRequest(company, request);

        Company saved = companyRepository.save(company);
        return companyMapper.toProfileResponse(saved);
    }

    private Company findDetailedCompanyByUserId(Long userId) {
        return companyRepository.findDetailedByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Company profile not found for user id: " + userId));
    }

    private Company findDetailedCompanyById(Long companyId) {
        return companyRepository.findDetailedById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Company profile not found with id: " + companyId));
    }

    private boolean hasProtectedIdentityChanges(Company existing, CompanyProfileRequest request) {
        String incomingWebsite = (request.getWebsite() == null || request.getWebsite().isBlank())
                ? null
                : request.getWebsite().trim();
        return !Objects.equals(existing.getCompanyName(), request.getCompanyName().trim())
                || !Objects.equals(existing.getIndustry(), request.getIndustry().trim())
                || !Objects.equals(existing.getWebsite(), incomingWebsite)
                || !Objects.equals(existing.getContactEmail(), EmailNormalizer.normalize(request.getContactEmail()));
    }
}
