package com.placement.company.service;

import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.service.RefreshTokenService;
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
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.security.BranchAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Business logic for company profile creation, recruiter details, filtering, and admin verification.
 */
@Service
@RequiredArgsConstructor
public class CompanyService {

    private static final Set<String> ALLOWED_COMPANY_SORT_PROPERTIES = Set.of(
            "id",
            "companyName",
            "industry",
            "location",
            "companySize",
            "verificationStatus",
            "createdAt",
            "updatedAt",
            "user.fullName",
            "user.email"
    );

    private static final String ALLOWED_COMPANY_SORT_LIST =
            "id, companyName, industry, location, companySize, verificationStatus, createdAt, updatedAt, user.fullName, user.email";

    private static final Set<String> ALLOWED_UNPROFILED_USER_SORT_PROPERTIES = Set.of(
            "id",
            "fullName",
            "email",
            "enabled",
            "createdAt"
    );

    private static final String ALLOWED_UNPROFILED_USER_SORT_LIST =
            "id, fullName, email, enabled, createdAt";

    private final CompanyRepository companyRepository;
    private final UserAccountLookupService userAccountLookupService;
    private final RefreshTokenService refreshTokenService;
    private final CompanyMapper companyMapper;
    private final PlacementDriveRepository driveRepository;
    private final BranchAccessService branchAccessService;

    @Transactional
    public CompanyProfileResponse createOwnProfile(Long userId, CompanyProfileRequest request) {
        User user = userAccountLookupService.getRequiredUserForUpdate(userId);
        if (user.getRole() != UserRole.COMPANY) {
            throw new ForbiddenOperationException("Only users with COMPANY role can create a company profile");
        }
        return createCompanyForUser(user, request);
    }

    @Transactional
    public CompanyProfileResponse createCompanyByAdmin(AdminCreateCompanyRequest request) {
        User user = userAccountLookupService.getRequiredUserForUpdate(request.getUserId());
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
        validateSort(pageable, ALLOWED_COMPANY_SORT_PROPERTIES, ALLOWED_COMPANY_SORT_LIST);
        Specification<Company> spec = CompanySpecifications.filterBy(
                industry, location, companySize, verificationStatus, search
        );
        Page<CompanySummaryResponse> page = companyRepository.findAll(spec, pageable)
                .map(companyMapper::toSummaryResponse);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public PagedResponse<UnprofiledCompanyUserResponse> listUnprofiledCompanyUsers(
            String search,
            Pageable pageable
    ) {
        validateSort(pageable, ALLOWED_UNPROFILED_USER_SORT_PROPERTIES, ALLOWED_UNPROFILED_USER_SORT_LIST);
        String searchPattern = (search == null || search.isBlank())
                ? null
                : "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
        Page<UnprofiledCompanyUserResponse> page = companyRepository
                .findUnprofiledCompanyUsers(searchPattern, pageable)
                .map(UnprofiledCompanyUserResponse::from);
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
    public CompanyProfileResponse updateCompanyAccountStatus(
            Long companyId,
            CompanyAccountStatusRequest request
    ) {
        Company company = findDetailedCompanyById(companyId);
        User user = userAccountLookupService.getRequiredUserForUpdate(company.getUser().getId());
        boolean targetEnabled = Boolean.TRUE.equals(request.getEnabled());
        user.setEnabled(targetEnabled);
        if (!targetEnabled) {
            refreshTokenService.revokeAllUserTokens(user.getId());
        }
        return companyMapper.toProfileResponse(company);
    }

    @Transactional
    public void deleteCompany(Long actingUserId, Long companyId) {
        branchAccessService.requireSuperAdmin(actingUserId);
        Long userId = companyRepository.findUserIdByCompanyId(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Company profile not found with id: " + companyId));
        // Lock User before Company to respect the User -> Company lock ordering invariant.
        User user = userAccountLookupService.getRequiredUserForUpdate(userId);
        Company company = companyRepository.findByIdForUpdate(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Company profile not found with id: " + companyId));

        if (driveRepository.existsByCompanyId(companyId)) {
            throw new DuplicateResourceException("Cannot delete company because placement drives exist");
        }

        user.setEnabled(false);
        companyRepository.delete(company);
        companyRepository.flush();

        // Revoke tokens after flushing entity mutations because bulk update clears the persistence context.
        refreshTokenService.revokeAllUserTokens(userId);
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

        try {
            Company saved = companyRepository.saveAndFlush(company);
            return companyMapper.toProfileResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            if (companyRepository.existsByUserId(user.getId())) {
                throw new DuplicateResourceException("Company profile already exists for this user");
            }
            if (companyRepository.existsByCompanyNameIgnoreCase(normalizedName)) {
                throw new DuplicateResourceException("A company profile with this name already exists");
            }
            throw new DuplicateResourceException("Company profile conflicts with an existing record");
        }
    }

    private void validateSort(Pageable pageable, Set<String> allowedProperties, String allowedList) {
        if (pageable == null || pageable.getSort().isUnsorted()) {
            return;
        }
        for (Sort.Order order : pageable.getSort()) {
            String property = order.getProperty();
            if (!allowedProperties.contains(property)) {
                throw new BadRequestException(
                        "Unsupported sort field '" + property + "'. Allowed fields: " + allowedList
                );
            }
        }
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
