package com.placement.admin.service;

import com.placement.admin.dto.*;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.auth.service.RefreshTokenService;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.common.response.PagedResponse;
import com.placement.security.AdminScope;
import com.placement.security.BranchAccessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-18T18:30:00Z"), ZoneOffset.UTC);

    @Mock
    private UserRepository userRepository;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private BranchAccessService branchAccessService;

    private PasswordEncoder passwordEncoder;
    private AdminUserService adminUserService;
    private AdminScope superScope;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        adminUserService = new AdminUserService(
                userRepository, passwordEncoder, refreshTokenService, branchAccessService, FIXED_CLOCK
        );
        superScope = new AdminScope(1L, UserRole.SUPER_ADMIN, null);
    }

    @Test
    void createBranchAdmin_succeedsAndEnforcesInstitutionAndBranchAdminRole() {
        when(branchAccessService.requireSuperAdmin(1L)).thenReturn(superScope);
        when(userRepository.existsByEmail("it.hod@jecrc.ac.in")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(12L);
            return u;
        });

        CreateBranchAdminRequest req = new CreateBranchAdminRequest();
        req.setFullName("  Dr. Meera Nair  ");
        req.setEmail("  IT.HoD@JECRC.AC.IN ");
        req.setPassword("StrongPass@123");
        req.setBranch(DepartmentBranch.IT);
        req.setInstitution("JECRC_UNIVERSITY"); // must be ignored

        AdminUserResponse response = adminUserService.createBranchAdmin(1L, req);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();

        assertThat(saved.getFullName()).isEqualTo("Dr. Meera Nair");
        assertThat(saved.getEmail()).isEqualTo("it.hod@jecrc.ac.in");
        assertThat(passwordEncoder.matches("StrongPass@123", saved.getPassword())).isTrue();
        assertThat(saved.getRole()).isEqualTo(UserRole.BRANCH_ADMIN);
        assertThat(saved.getInstitution()).isEqualTo(Institution.JECRC_FOUNDATION);
        assertThat(saved.getBranch()).isEqualTo(DepartmentBranch.IT);
        assertThat(saved.isEnabled()).isTrue();
        assertThat(saved.isEmailVerified()).isTrue();
        assertThat(saved.getEmailVerifiedAt()).isEqualTo(LocalDateTime.ofInstant(FIXED_CLOCK.instant(), ZoneOffset.UTC));

        assertThat(response.getId()).isEqualTo(12L);
        assertThat(response.getRole()).isEqualTo(UserRole.BRANCH_ADMIN);
        assertThat(response.getInstitution()).isEqualTo(Institution.JECRC_FOUNDATION);
        assertThat(response.getBranch()).isEqualTo(DepartmentBranch.IT);
    }

    @Test
    void createBranchAdmin_rejectsDuplicateEmailMissingBranchOrEscalation() {
        when(branchAccessService.requireSuperAdmin(1L)).thenReturn(superScope);

        CreateBranchAdminRequest escalated = new CreateBranchAdminRequest();
        escalated.setFullName("Escalated User");
        escalated.setEmail("escalate@jecrc.ac.in");
        escalated.setPassword("StrongPass@123");
        escalated.setBranch(DepartmentBranch.CSE);
        escalated.setRole(UserRole.SUPER_ADMIN);

        assertThatThrownBy(() -> adminUserService.createBranchAdmin(1L, escalated))
                .isInstanceOf(ForbiddenOperationException.class);

        CreateBranchAdminRequest missingBranch = new CreateBranchAdminRequest();
        missingBranch.setFullName("Valid Name");
        missingBranch.setEmail("valid@jecrc.ac.in");
        missingBranch.setPassword("StrongPass@123");
        missingBranch.setBranch(null);

        assertThatThrownBy(() -> adminUserService.createBranchAdmin(1L, missingBranch))
                .isInstanceOf(BadRequestException.class);

        CreateBranchAdminRequest dup = new CreateBranchAdminRequest();
        dup.setFullName("Valid Name");
        dup.setEmail("existing@jecrc.ac.in");
        dup.setPassword("StrongPass@123");
        dup.setBranch(DepartmentBranch.CSE);
        when(userRepository.existsByEmail("existing@jecrc.ac.in")).thenReturn(true);

        assertThatThrownBy(() -> adminUserService.createBranchAdmin(1L, dup))
                .isInstanceOf(DuplicateResourceException.class);

        verify(userRepository, never()).save(any());
    }

    @Test
    void nonSuperAdminCaller_isRejectedByBranchAccessService() {
        when(branchAccessService.requireSuperAdmin(9L))
                .thenThrow(new ForbiddenOperationException("Only SUPER_ADMIN is authorized"));

        CreateBranchAdminRequest req = new CreateBranchAdminRequest();
        req.setFullName("Test");
        req.setEmail("test@jecrc.ac.in");
        req.setPassword("StrongPass@123");
        req.setBranch(DepartmentBranch.IT);

        assertThatThrownBy(() -> adminUserService.createBranchAdmin(9L, req))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> adminUserService.listAdminUsers(9L, null, null, null, null, PageRequest.of(0, 10)))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> adminUserService.getAdminUserById(9L, 2L))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void listAndGet_filterAdminsSafelyAndHideNonAdmins() {
        when(branchAccessService.requireSuperAdmin(1L)).thenReturn(superScope);

        assertThatThrownBy(() -> adminUserService.listAdminUsers(
                1L, UserRole.STUDENT, null, null, null, PageRequest.of(0, 10)))
                .isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> adminUserService.listAdminUsers(
                1L, null, "MECH", null, null, PageRequest.of(0, 10)))
                .isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> adminUserService.listAdminUsers(
                1L, null, "AI", null, null, PageRequest.of(0, 10)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("AIDS");

        User itAdmin = buildUser(10L, "IT Admin", "it@jecrc.ac.in", UserRole.BRANCH_ADMIN, DepartmentBranch.IT, true);
        Pageable pageable = PageRequest.of(0, 10);
        when(userRepository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(itAdmin), pageable, 1));

        PagedResponse<AdminUserResponse> page = adminUserService.listAdminUsers(
                1L, UserRole.BRANCH_ADMIN, "it", true, "IT", pageable
        );
        assertThat(page.getTotalElements()).isEqualTo(1L);
        assertThat(page.getContent().get(0).getBranch()).isEqualTo(DepartmentBranch.IT);

        User student = buildUser(50L, "Student", "s.it27@jecrc.ac.in", UserRole.STUDENT, DepartmentBranch.IT, true);
        when(userRepository.findById(50L)).thenReturn(Optional.of(student));
        assertThatThrownBy(() -> adminUserService.getAdminUserById(1L, 50L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void listAdminUsers_acceptsValidCreatedAtDesc_andRejectsInvalidOrDisallowedSortFields() {
        when(branchAccessService.requireSuperAdmin(1L)).thenReturn(superScope);

        User superAdmin = buildUser(1L, "Chief Admin", "chief@jecrc.ac.in", UserRole.SUPER_ADMIN, null, true);
        Pageable validPageable = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt"));
        when(userRepository.findAll(any(Specification.class), eq(validPageable)))
                .thenReturn(new PageImpl<>(List.of(superAdmin), validPageable, 1));

        PagedResponse<AdminUserResponse> validResponse = adminUserService.listAdminUsers(
                1L, null, null, null, null, validPageable
        );
        assertThat(validResponse.getTotalElements()).isEqualTo(1L);
        verify(userRepository, times(1)).findAll(any(Specification.class), eq(validPageable));

        Pageable swaggerPlaceholderSort = PageRequest.of(0, 1, Sort.by("[\"string\"]"));
        assertThatThrownBy(() -> adminUserService.listAdminUsers(
                1L, null, null, null, null, swaggerPlaceholderSort))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported sort field '[\"string\"]'");

        Pageable disallowedPasswordSort = PageRequest.of(0, 10, Sort.by("password"));
        assertThatThrownBy(() -> adminUserService.listAdminUsers(
                1L, null, null, null, null, disallowedPasswordSort))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported sort field 'password'");

        verifyNoMoreInteractions(userRepository);
    }

    @Test
    void updateBranchAdmin_andChangeBranch_preventEscalationAndRevokeRefreshTokens() {
        when(branchAccessService.requireSuperAdmin(1L)).thenReturn(superScope);
        User branchAdmin = buildUser(10L, "IT Admin", "it@jecrc.ac.in", UserRole.BRANCH_ADMIN, DepartmentBranch.IT, true);
        when(userRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(branchAdmin));
        when(userRepository.existsByEmailAndIdNot("cse@jecrc.ac.in", 10L)).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateBranchAdminRequest escalate = new UpdateBranchAdminRequest();
        escalate.setFullName("IT Admin");
        escalate.setEmail("it@jecrc.ac.in");
        escalate.setBranch(DepartmentBranch.IT);
        escalate.setRole(UserRole.SUPER_ADMIN);
        assertThatThrownBy(() -> adminUserService.updateBranchAdmin(1L, 10L, escalate))
                .isInstanceOf(ForbiddenOperationException.class);

        UpdateBranchAdminRequest validUpdate = new UpdateBranchAdminRequest();
        validUpdate.setFullName("  CSE Admin ");
        validUpdate.setEmail("CSE@JECRC.AC.IN");
        validUpdate.setBranch(DepartmentBranch.CSE);
        validUpdate.setInstitution("EXTERNAL_UNI");

        AdminUserResponse updated = adminUserService.updateBranchAdmin(1L, 10L, validUpdate);
        assertThat(updated.getBranch()).isEqualTo(DepartmentBranch.CSE);
        assertThat(updated.getInstitution()).isEqualTo(Institution.JECRC_FOUNDATION);
        assertThat(updated.getRole()).isEqualTo(UserRole.BRANCH_ADMIN);
        verify(refreshTokenService, times(1)).revokeAllUserTokens(10L);

        // Same-branch patch is idempotent without redundant revocation
        UpdateBranchAdminBranchRequest sameBranch = new UpdateBranchAdminBranchRequest();
        sameBranch.setBranch(DepartmentBranch.CSE);
        adminUserService.changeBranch(1L, 10L, sameBranch);
        verify(refreshTokenService, times(1)).revokeAllUserTokens(10L);

        // Different branch patch revokes tokens
        UpdateBranchAdminBranchRequest newBranch = new UpdateBranchAdminBranchRequest();
        newBranch.setBranch(DepartmentBranch.AIDS);
        AdminUserResponse reassigned = adminUserService.changeBranch(1L, 10L, newBranch);
        assertThat(reassigned.getBranch()).isEqualTo(DepartmentBranch.AIDS);
        verify(refreshTokenService, times(2)).revokeAllUserTokens(10L);
    }

    @Test
    void updateStatus_blocksSelfDisableAndLastSuperAdminAndRevokesDisabledTokens() {
        when(branchAccessService.requireSuperAdmin(1L)).thenReturn(superScope);

        User actingSuper = buildUser(1L, "Chief Admin", "chief@jecrc.ac.in", UserRole.SUPER_ADMIN, null, true);
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(actingSuper));

        UpdateAdminStatusRequest disable = new UpdateAdminStatusRequest();
        disable.setEnabled(false);

        assertThatThrownBy(() -> adminUserService.updateStatus(1L, 1L, disable))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("own admin account");

        User otherSuper = buildUser(2L, "Other Super", "other@jecrc.ac.in", UserRole.SUPER_ADMIN, null, true);
        actingSuper.setEnabled(false); // simulate Scenario where user 2 is last enabled SUPER_ADMIN
        when(userRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(otherSuper));
        when(userRepository.countByRoleAndEnabledTrueAndIdNot(UserRole.SUPER_ADMIN, 2L)).thenReturn(0L);

        assertThatThrownBy(() -> adminUserService.updateStatus(1L, 2L, disable))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("last enabled SUPER_ADMIN");

        User branchAdmin = buildUser(10L, "IT Admin", "it@jecrc.ac.in", UserRole.BRANCH_ADMIN, DepartmentBranch.IT, true);
        when(userRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(branchAdmin));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminUserResponse disabledResp = adminUserService.updateStatus(1L, 10L, disable);
        assertThat(disabledResp.isEnabled()).isFalse();
        verify(refreshTokenService).revokeAllUserTokens(10L);
    }

    private User buildUser(
            Long id,
            String fullName,
            String email,
            UserRole role,
            DepartmentBranch branch,
            boolean enabled
    ) {
        User u = new User();
        u.setId(id);
        u.setFullName(fullName);
        u.setEmail(email);
        u.setPassword("hashed-secret");
        u.setRole(role);
        u.setInstitution(role == UserRole.BRANCH_ADMIN || role == UserRole.STUDENT ? Institution.JECRC_FOUNDATION : null);
        u.setBranch(branch);
        u.setEnabled(enabled);
        u.setEmailVerified(true);
        return u;
    }
}
