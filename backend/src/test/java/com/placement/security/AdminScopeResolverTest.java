package com.placement.security;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.common.exception.ForbiddenOperationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminScopeResolverTest {

    @Mock
    private UserRepository userRepository;

    private AdminScopeResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new AdminScopeResolver(userRepository);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void resolveForUser_grantsFullEightBranchScopeForSuperAdmin() {
        User superAdmin = buildAdmin(1L, "tpo@jecrc.ac.in", UserRole.SUPER_ADMIN, null, true);
        when(userRepository.findById(1L)).thenReturn(Optional.of(superAdmin));

        AdminScope scope = resolver.resolveForUser(1L);

        assertThat(scope.isSuperAdmin()).isTrue();
        assertThat(scope.isBranchAdmin()).isFalse();
        assertThat(scope.assignedBranch()).isNull();
        assertThat(scope.allowedBranches()).containsExactlyInAnyOrder(DepartmentBranch.values());
        assertThat(scope.allowedBranchCodes()).containsExactlyInAnyOrder(
                "CSE", "IT", "CSAI", "ME", "CE", "EE", "AIDS", "ECE"
        );
    }

    @Test
    void resolveCurrentAdmin_loadsFreshBranchFromDatabaseRatherThanStaleSecurityPrincipal() {
        // SecurityContext initially holds IT branch on UserPrincipal
        User stalePrincipalUser = buildAdmin(5L, "admin@jecrc.ac.in", UserRole.BRANCH_ADMIN, DepartmentBranch.IT, true);
        UserPrincipal principal = UserPrincipal.from(stalePrincipalUser);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );

        // Database now holds updated CSE assignment
        User freshDbUser = buildAdmin(5L, "admin@jecrc.ac.in", UserRole.BRANCH_ADMIN, DepartmentBranch.CSE, true);
        when(userRepository.findById(5L)).thenReturn(Optional.of(freshDbUser));

        AdminScope scope = resolver.resolveCurrentAdmin();

        assertThat(scope.isBranchAdmin()).isTrue();
        assertThat(scope.assignedBranch()).isEqualTo(DepartmentBranch.CSE);
        assertThat(scope.allowedBranchCodes()).containsExactly("CSE");
    }

    @Test
    void resolveForUser_failsClosedForDisabledNonAdminOrInvalidScopes() {
        User disabled = buildAdmin(2L, "disabled@jecrc.ac.in", UserRole.SUPER_ADMIN, null, false);
        when(userRepository.findById(2L)).thenReturn(Optional.of(disabled));
        assertThatThrownBy(() -> resolver.resolveForUser(2L))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("disabled");

        User student = buildAdmin(3L, "student.it27@jecrc.ac.in", UserRole.STUDENT, DepartmentBranch.IT, true);
        when(userRepository.findById(3L)).thenReturn(Optional.of(student));
        assertThatThrownBy(() -> resolver.resolveForUser(3L))
                .isInstanceOf(ForbiddenOperationException.class);

        User unassignedBranchAdmin = buildAdmin(4L, "branch@jecrc.ac.in", UserRole.BRANCH_ADMIN, null, true);
        when(userRepository.findById(4L)).thenReturn(Optional.of(unassignedBranchAdmin));
        assertThatThrownBy(() -> resolver.resolveForUser(4L))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("branch assignment");

        User branchRestrictedSuperAdmin = buildAdmin(6L, "super@jecrc.ac.in", UserRole.SUPER_ADMIN, DepartmentBranch.ME, true);
        when(userRepository.findById(6L)).thenReturn(Optional.of(branchRestrictedSuperAdmin));
        assertThatThrownBy(() -> resolver.resolveForUser(6L))
                .isInstanceOf(ForbiddenOperationException.class);

        when(userRepository.findById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> resolver.resolveForUser(999L))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void resolveCurrentAdmin_andSuperAdmin_failWhenUnauthenticatedOrBranchAdmin() {
        assertThatThrownBy(() -> resolver.resolveCurrentAdmin())
                .isInstanceOf(ForbiddenOperationException.class);

        User branchAdmin = buildAdmin(7L, "aids@jecrc.ac.in", UserRole.BRANCH_ADMIN, DepartmentBranch.AIDS, true);
        UserPrincipal principal = UserPrincipal.from(branchAdmin);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );
        when(userRepository.findById(7L)).thenReturn(Optional.of(branchAdmin));

        assertThatThrownBy(() -> resolver.resolveCurrentSuperAdmin())
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("SUPER_ADMIN");
    }

    private User buildAdmin(Long id, String email, UserRole role, DepartmentBranch branch, boolean enabled) {
        User user = new User();
        user.setId(id);
        user.setFullName("Test User");
        user.setEmail(email);
        user.setPassword("hashed");
        user.setRole(role);
        user.setBranch(branch);
        user.setEnabled(enabled);
        user.setEmailVerified(true);
        return user;
    }
}
