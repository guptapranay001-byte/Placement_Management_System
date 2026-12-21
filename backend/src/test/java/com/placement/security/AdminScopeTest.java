package com.placement.security;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.UserRole;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AdminScopeTest {

    @Test
    void branchAdminCanAccessDriveBranches_failsClosedForNullOrEmpty() {
        AdminScope branchAdmin = new AdminScope(5L, UserRole.BRANCH_ADMIN, DepartmentBranch.CSE);

        assertThat(branchAdmin.canAccessDriveBranches(null)).isFalse();
        assertThat(branchAdmin.canAccessDriveBranches(Collections.emptyList())).isFalse();
    }

    @Test
    void branchAdminCanAccessDriveBranches_enforcesExactBranchAndOfficialSeparation() {
        AdminScope cseAdmin = new AdminScope(5L, UserRole.BRANCH_ADMIN, DepartmentBranch.CSE);
        AdminScope aidsAdmin = new AdminScope(6L, UserRole.BRANCH_ADMIN, DepartmentBranch.AIDS);

        assertThat(cseAdmin.canAccessDriveBranches(List.of("CSE", "IT"))).isTrue();
        assertThat(cseAdmin.canAccessDriveBranches(List.of("CSAI", "IT"))).isFalse();
        assertThat(cseAdmin.canAccessDriveBranches(List.of("AI"))).isFalse();

        assertThat(aidsAdmin.canAccessDriveBranches(List.of("AIDS"))).isTrue();
        assertThat(aidsAdmin.canAccessDriveBranches(List.of("AI"))).isFalse();
        assertThat(aidsAdmin.canAccessDriveBranches(List.of("CSAI"))).isFalse();
    }

    @Test
    void superAdminCanAccessDriveBranches_allowsNullEmptyAndAnyBranch() {
        AdminScope superAdmin = new AdminScope(2L, UserRole.SUPER_ADMIN, null);

        assertThat(superAdmin.canAccessDriveBranches(null)).isTrue();
        assertThat(superAdmin.canAccessDriveBranches(Collections.emptyList())).isTrue();
        assertThat(superAdmin.canAccessDriveBranches(List.of("IT", "AIDS"))).isTrue();
    }
}
