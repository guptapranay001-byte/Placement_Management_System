package com.placement.security;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.UserRole;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.ForbiddenOperationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BranchAccessServiceTest {

    @Mock
    private AdminScopeResolver adminScopeResolver;

    private BranchAccessService branchAccessService;
    private AdminScope superScope;
    private AdminScope itScope;

    @BeforeEach
    void setUp() {
        branchAccessService = new BranchAccessService(adminScopeResolver);
        superScope = new AdminScope(1L, UserRole.SUPER_ADMIN, null);
        itScope = new AdminScope(2L, UserRole.BRANCH_ADMIN, DepartmentBranch.IT);
    }

    @Test
    void requireSuperAdmin_andRequireAssignedBranch_enforceHierarchy() {
        when(adminScopeResolver.resolveForUser(1L)).thenReturn(superScope);
        when(adminScopeResolver.resolveForUser(2L)).thenReturn(itScope);

        assertThat(branchAccessService.requireSuperAdmin(1L)).isEqualTo(superScope);
        assertThatThrownBy(() -> branchAccessService.requireSuperAdmin(2L))
                .isInstanceOf(ForbiddenOperationException.class);

        assertThat(branchAccessService.requireAssignedBranch(2L)).isEqualTo(DepartmentBranch.IT);
        assertThatThrownBy(() -> branchAccessService.requireAssignedBranch(1L))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void resolveBranchFilter_blocksCrossBranchTamperingForBranchAdmin() {
        assertThat(branchAccessService.resolveBranchFilter(superScope, null)).isNull();
        assertThat(branchAccessService.resolveBranchFilter(superScope, " csai ")).isEqualTo("CSAI");
        assertThat(branchAccessService.resolveBranchFilter(superScope, " aids ")).isEqualTo("AIDS");
        assertThatThrownBy(() -> branchAccessService.resolveBranchFilter(superScope, "AI"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> branchAccessService.resolveBranchFilter(superScope, "BIOTECH"))
                .isInstanceOf(BadRequestException.class);

        assertThat(branchAccessService.resolveBranchFilter(itScope, null)).isEqualTo("IT");
        assertThat(branchAccessService.resolveBranchFilter(itScope, "  ")).isEqualTo("IT");
        assertThat(branchAccessService.resolveBranchFilter(itScope, "it")).isEqualTo("IT");

        assertThatThrownBy(() -> branchAccessService.resolveBranchFilter(itScope, "CSE"))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("not authorized");

        assertThatThrownBy(() -> branchAccessService.resolveBranchFilter(itScope, "AI"))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> branchAccessService.resolveBranchFilter(itScope, "UNKNOWN"))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void assertCanAccessStudentBranch_andDriveBranches_failClosedOnMismatches() {
        branchAccessService.assertCanAccessStudentBranch(superScope, "ME");
        branchAccessService.assertCanAccessStudentBranch(itScope, "it");

        assertThatThrownBy(() -> branchAccessService.assertCanAccessStudentBranch(itScope, "CSE"))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> branchAccessService.assertCanAccessStudentBranch(itScope, null))
                .isInstanceOf(ForbiddenOperationException.class);

        branchAccessService.assertCanAccessDriveBranches(superScope, List.of("ME"));
        branchAccessService.assertCanAccessDriveBranches(superScope, List.of());
        branchAccessService.assertCanAccessDriveBranches(itScope, List.of("CSE", "it"));

        assertThatThrownBy(() -> branchAccessService.assertCanAccessDriveBranches(itScope, List.of()))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> branchAccessService.assertCanAccessDriveBranches(itScope, List.of("CSE", "AIDS")))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void allEightBranches_enforceStrictIndependentScopeIsolation() {
        assertThat(DepartmentBranch.values()).hasSize(8);

        for (DepartmentBranch ownBranch : DepartmentBranch.values()) {
            AdminScope scope = new AdminScope(100L, UserRole.BRANCH_ADMIN, ownBranch);
            assertThat(branchAccessService.resolveBranchFilter(scope, null)).isEqualTo(ownBranch.getCode());
            assertThat(branchAccessService.resolveBranchFilter(scope, ownBranch.getCode())).isEqualTo(ownBranch.getCode());
            branchAccessService.assertCanAccessStudentBranch(scope, ownBranch.getCode());

            for (DepartmentBranch otherBranch : DepartmentBranch.values()) {
                if (otherBranch == ownBranch) {
                    continue;
                }
                assertThatThrownBy(() -> branchAccessService.resolveBranchFilter(scope, otherBranch.getCode()))
                        .isInstanceOf(ForbiddenOperationException.class);
                assertThatThrownBy(() -> branchAccessService.assertCanAccessStudentBranch(scope, otherBranch.getCode()))
                        .isInstanceOf(ForbiddenOperationException.class);
            }
        }
    }
}
