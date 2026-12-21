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
import com.placement.company.dto.*;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.repository.CompanyRepository;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.security.AdminScope;
import com.placement.security.AdminScopeResolver;
import com.placement.security.BranchAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CompanyServiceTest {

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private UserAccountLookupService userAccountLookupService;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private PlacementDriveRepository driveRepository;

    @Mock
    private AdminScopeResolver adminScopeResolver;

    private BranchAccessService branchAccessService;
    private CompanyMapper companyMapper;
    private CompanyService companyService;
    private User companyUser;
    private AdminScope superScope;

    @BeforeEach
    void setUp() {
        branchAccessService = new BranchAccessService(adminScopeResolver);
        companyMapper = new CompanyMapper();
        companyService = new CompanyService(
                companyRepository,
                userAccountLookupService,
                refreshTokenService,
                companyMapper,
                driveRepository,
                branchAccessService
        );
        superScope = new AdminScope(1L, UserRole.SUPER_ADMIN, null);

        companyUser = new User();
        companyUser.setId(21L);
        companyUser.setFullName("Acme Talent Team");
        companyUser.setEmail("talent@acme.com");
        companyUser.setRole(UserRole.COMPANY);
        companyUser.setEnabled(true);
    }

    @Test
    void createOwnProfile_normalizesEmailsTrimsFieldsAndSetsPendingStatus() {
        CompanyProfileRequest request = buildValidProfileRequest();
        request.setCompanyName("  Acme Cloud Labs  ");
        request.setContactEmail("  Careers@Acme.com ");
        request.getRecruiterInfo().setEmail("  Meera.Nair@Acme.com ");

        when(userAccountLookupService.getRequiredUserForUpdate(21L)).thenReturn(companyUser);
        when(companyRepository.existsByUserId(21L)).thenReturn(false);
        when(companyRepository.existsByCompanyNameIgnoreCase("Acme Cloud Labs")).thenReturn(false);
        when(companyRepository.saveAndFlush(any(Company.class))).thenAnswer(inv -> {
            Company saved = inv.getArgument(0);
            saved.setId(201L);
            return saved;
        });

        CompanyProfileResponse response = companyService.createOwnProfile(21L, request);

        ArgumentCaptor<Company> captor = ArgumentCaptor.forClass(Company.class);
        verify(companyRepository).saveAndFlush(captor.capture());

        Company saved = captor.getValue();
        assertThat(saved.getCompanyName()).isEqualTo("Acme Cloud Labs");
        assertThat(saved.getContactEmail()).isEqualTo("careers@acme.com");
        assertThat(saved.getRecruiterInfo().getEmail()).isEqualTo("meera.nair@acme.com");
        assertThat(saved.getVerificationStatus()).isEqualTo(CompanyVerificationStatus.PENDING);
        assertThat(response.getId()).isEqualTo(201L);
    }

    @Test
    void createOwnProfile_rejectsNonCompanyUser() {
        companyUser.setRole(UserRole.STUDENT);
        when(userAccountLookupService.getRequiredUserForUpdate(21L)).thenReturn(companyUser);

        assertThatThrownBy(() -> companyService.createOwnProfile(21L, buildValidProfileRequest()))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void createOwnProfile_rejectsDuplicateUserProfileOrCompanyName() {
        when(userAccountLookupService.getRequiredUserForUpdate(21L)).thenReturn(companyUser);
        when(companyRepository.existsByUserId(21L)).thenReturn(true);

        assertThatThrownBy(() -> companyService.createOwnProfile(21L, buildValidProfileRequest()))
                .isInstanceOf(DuplicateResourceException.class);

        when(companyRepository.existsByUserId(21L)).thenReturn(false);
        when(companyRepository.existsByCompanyNameIgnoreCase("Acme Cloud Labs")).thenReturn(true);

        assertThatThrownBy(() -> companyService.createOwnProfile(21L, buildValidProfileRequest()))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void createCompanyByAdmin_rejectsNonCompanyUserRole() {
        User studentUser = new User();
        studentUser.setId(77L);
        studentUser.setRole(UserRole.STUDENT);

        AdminCreateCompanyRequest request = new AdminCreateCompanyRequest();
        request.setUserId(77L);
        request.setCompanyName("TechNova");
        request.setIndustry("Software");
        request.setLocation("Bengaluru");
        request.setCompanySize(CompanySize.MEDIUM_201_1000);
        request.setContactEmail("hr@technova.io");
        request.setRecruiterInfo(buildValidProfileRequest().getRecruiterInfo());

        when(userAccountLookupService.getRequiredUserForUpdate(77L)).thenReturn(studentUser);

        assertThatThrownBy(() -> companyService.createCompanyByAdmin(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("COMPANY role");
    }

    @Test
    void updateOwnProfile_resetsVerificationWhenProtectedIdentityFieldsChange() {
        Company existing = new Company();
        existing.setId(50L);
        existing.setUser(companyUser);
        existing.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        existing.setVerifiedAt(LocalDateTime.now().minusDays(2));
        existing.setVerifiedByUserId(1L);
        companyMapper.applyProfileRequest(existing, buildValidProfileRequest());

        CompanyProfileRequest updateRequest = buildValidProfileRequest();
        updateRequest.setWebsite("https://new-acme-domain.example.com");

        when(companyRepository.findDetailedByUserId(21L)).thenReturn(Optional.of(existing));
        when(companyRepository.existsByCompanyNameIgnoreCaseAndIdNot("Acme Cloud Labs", 50L)).thenReturn(false);
        when(companyRepository.save(any(Company.class))).thenAnswer(inv -> inv.getArgument(0));

        CompanyProfileResponse response = companyService.updateOwnProfile(21L, updateRequest);

        assertThat(response.getVerificationStatus()).isEqualTo(CompanyVerificationStatus.PENDING);
        assertThat(response.getVerifiedAt()).isNull();
        assertThat(response.getVerifiedByUserId()).isNull();
        assertThat(response.getVerificationRemarks()).contains("re-verification");
    }

    @Test
    void updateOwnProfile_preservesVerificationWhenOnlyNonIdentityFieldsChange() {
        Company existing = new Company();
        existing.setId(50L);
        existing.setUser(companyUser);
        existing.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        existing.setVerifiedAt(LocalDateTime.now().minusDays(1));
        existing.setVerifiedByUserId(1L);
        companyMapper.applyProfileRequest(existing, buildValidProfileRequest());

        CompanyProfileRequest updateRequest = buildValidProfileRequest();
        updateRequest.setDescription("Updated engineering campus overview.");
        updateRequest.setLocation("Pune, India");

        when(companyRepository.findDetailedByUserId(21L)).thenReturn(Optional.of(existing));
        when(companyRepository.existsByCompanyNameIgnoreCaseAndIdNot("Acme Cloud Labs", 50L)).thenReturn(false);
        when(companyRepository.save(any(Company.class))).thenAnswer(inv -> inv.getArgument(0));

        CompanyProfileResponse response = companyService.updateOwnProfile(21L, updateRequest);

        assertThat(response.getVerificationStatus()).isEqualTo(CompanyVerificationStatus.VERIFIED);
        assertThat(response.getVerifiedByUserId()).isEqualTo(1L);
    }

    @Test
    void updateVerificationStatus_setsVerifiedMetadataAndRequiresRemarksOnReject() {
        Company existing = new Company();
        existing.setId(50L);
        existing.setUser(companyUser);
        when(companyRepository.findDetailedById(50L)).thenReturn(Optional.of(existing));

        CompanyVerificationRequest rejectMissingRemarks = new CompanyVerificationRequest();
        rejectMissingRemarks.setVerificationStatus(CompanyVerificationStatus.REJECTED);
        rejectMissingRemarks.setVerificationRemarks(" ");

        assertThatThrownBy(() -> companyService.updateVerificationStatus(50L, 1L, rejectMissingRemarks))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("remarks");

        CompanyVerificationRequest approve = new CompanyVerificationRequest();
        approve.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        approve.setVerificationRemarks("MCA registration verified");

        when(companyRepository.save(any(Company.class))).thenAnswer(inv -> inv.getArgument(0));

        CompanyProfileResponse verified = companyService.updateVerificationStatus(50L, 99L, approve);
        assertThat(verified.getVerificationStatus()).isEqualTo(CompanyVerificationStatus.VERIFIED);
        assertThat(verified.getVerifiedByUserId()).isEqualTo(99L);
        assertThat(verified.getVerifiedAt()).isNotNull();
    }

    @Test
    void deleteCompany_throwsWhenNotFound() {
        when(adminScopeResolver.resolveForUser(1L)).thenReturn(superScope);
        when(companyRepository.findUserIdByCompanyId(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> companyService.deleteCompany(1L, 404L))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(driveRepository, refreshTokenService);
    }

    @Test
    void deleteCompany_rejectsWithConflictWhenDrivesExistAndLocksUserBeforeCompany() {
        Company company = new Company();
        company.setId(50L);
        company.setUser(companyUser);

        when(adminScopeResolver.resolveForUser(1L)).thenReturn(superScope);
        when(companyRepository.findUserIdByCompanyId(50L)).thenReturn(Optional.of(21L));
        when(userAccountLookupService.getRequiredUserForUpdate(21L)).thenReturn(companyUser);
        when(companyRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(company));
        when(driveRepository.existsByCompanyId(50L)).thenReturn(true);

        assertThatThrownBy(() -> companyService.deleteCompany(1L, 50L))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Cannot delete company because placement drives exist");

        assertThat(companyUser.isEnabled()).isTrue();
        InOrder inOrder = inOrder(companyRepository, userAccountLookupService, driveRepository);
        inOrder.verify(companyRepository).findUserIdByCompanyId(50L);
        inOrder.verify(userAccountLookupService).getRequiredUserForUpdate(21L);
        inOrder.verify(companyRepository).findByIdForUpdate(50L);
        inOrder.verify(driveRepository).existsByCompanyId(50L);
        verify(companyRepository, never()).delete(any(Company.class));
        verifyNoInteractions(refreshTokenService);
    }

    @Test
    void deleteCompany_deletesCompanyDisablesUserAndRevokesTokensWhenNoDrivesExist() {
        Company company = new Company();
        company.setId(50L);
        company.setUser(companyUser);

        when(adminScopeResolver.resolveForUser(1L)).thenReturn(superScope);
        when(companyRepository.findUserIdByCompanyId(50L)).thenReturn(Optional.of(21L));
        when(userAccountLookupService.getRequiredUserForUpdate(21L)).thenReturn(companyUser);
        when(companyRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(company));
        when(driveRepository.existsByCompanyId(50L)).thenReturn(false);

        companyService.deleteCompany(1L, 50L);

        assertThat(companyUser.isEnabled()).isFalse();
        InOrder inOrder = inOrder(companyRepository, userAccountLookupService, driveRepository, refreshTokenService);
        inOrder.verify(companyRepository).findUserIdByCompanyId(50L);
        inOrder.verify(userAccountLookupService).getRequiredUserForUpdate(21L);
        inOrder.verify(companyRepository).findByIdForUpdate(50L);
        inOrder.verify(driveRepository).existsByCompanyId(50L);
        inOrder.verify(companyRepository).delete(company);
        inOrder.verify(companyRepository).flush();
        inOrder.verify(refreshTokenService).revokeAllUserTokens(21L);
    }

    @Test
    void listCompaniesAndUnprofiledUsers_rejectUnsupportedAndSensitiveSortFields() {
        Pageable badCompanySort = PageRequest.of(0, 10, Sort.by("user.password"));
        assertThatThrownBy(() -> companyService.listCompanies(null, null, null, null, null, badCompanySort))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported sort field 'user.password'");

        Pageable badUserSort = PageRequest.of(0, 10, Sort.by("password"));
        assertThatThrownBy(() -> companyService.listUnprofiledCompanyUsers(null, badUserSort))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported sort field 'password'");

        Pageable validUserSort = PageRequest.of(0, 10, Sort.by("createdAt").descending());
        when(companyRepository.findUnprofiledCompanyUsers("%acme%", validUserSort))
                .thenReturn(new PageImpl<>(java.util.List.of(companyUser), validUserSort, 1));

        PagedResponse<UnprofiledCompanyUserResponse> res = companyService.listUnprofiledCompanyUsers(
                "  Acme ", validUserSort
        );
        assertThat(res.getContent()).hasSize(1);
        assertThat(res.getContent().get(0).getUserId()).isEqualTo(21L);
    }

    @Test
    void createOwnProfile_convertsConcurrentDataIntegrityViolationToDuplicateResource() {
        when(userAccountLookupService.getRequiredUserForUpdate(21L)).thenReturn(companyUser);
        when(companyRepository.existsByUserId(21L)).thenReturn(false, true);
        when(companyRepository.existsByCompanyNameIgnoreCase("Acme Cloud Labs")).thenReturn(false);
        when(companyRepository.saveAndFlush(any(Company.class)))
                .thenThrow(new DataIntegrityViolationException("Duplicate entry for user_id"));

        assertThatThrownBy(() -> companyService.createOwnProfile(21L, buildValidProfileRequest()))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Company profile already exists for this user");
    }

    @Test
    void updateCompanyAccountStatus_togglesEnabledAndRevokesRefreshTokensOnDisable() {
        Company existing = new Company();
        existing.setId(50L);
        existing.setUser(companyUser);
        companyMapper.applyProfileRequest(existing, buildValidProfileRequest());

        when(companyRepository.findDetailedById(50L)).thenReturn(Optional.of(existing));
        when(userAccountLookupService.getRequiredUserForUpdate(21L)).thenReturn(companyUser);

        CompanyAccountStatusRequest disableReq = new CompanyAccountStatusRequest();
        disableReq.setEnabled(false);

        CompanyProfileResponse disabled = companyService.updateCompanyAccountStatus(50L, disableReq);
        assertThat(disabled.isAccountEnabled()).isFalse();
        assertThat(companyUser.isEnabled()).isFalse();
        verify(refreshTokenService).revokeAllUserTokens(21L);

        CompanyAccountStatusRequest enableReq = new CompanyAccountStatusRequest();
        enableReq.setEnabled(true);

        CompanyProfileResponse enabled = companyService.updateCompanyAccountStatus(50L, enableReq);
        assertThat(enabled.isAccountEnabled()).isTrue();
        assertThat(companyUser.isEnabled()).isTrue();
        verifyNoMoreInteractions(refreshTokenService);
    }

    private CompanyProfileRequest buildValidProfileRequest() {
        RecruiterInfoDto recruiter = new RecruiterInfoDto();
        recruiter.setName("Meera Nair");
        recruiter.setDesignation("Campus Hiring Lead");
        recruiter.setEmail("meera.nair@acme.com");
        recruiter.setPhone("+91 9820011223");
        recruiter.setLinkedinUrl("https://linkedin.com/in/meeranair");

        CompanyProfileRequest request = new CompanyProfileRequest();
        request.setCompanyName("Acme Cloud Labs");
        request.setIndustry("Cloud Software");
        request.setWebsite("https://acme.com");
        request.setDescription("Enterprise cloud platform recruiting engineering graduates.");
        request.setLocation("Bengaluru, India");
        request.setCompanySize(CompanySize.LARGE_1001_5000);
        request.setContactEmail("careers@acme.com");
        request.setContactNumber("+91 8012345678");
        request.setLogoUrl("https://acme.com/logo.png");
        request.setRecruiterInfo(recruiter);
        return request;
    }
}
