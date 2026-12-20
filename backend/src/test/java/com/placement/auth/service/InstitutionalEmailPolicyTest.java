package com.placement.auth.service;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.UserRole;
import com.placement.common.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InstitutionalEmailPolicyTest {

    @ParameterizedTest
    @CsvSource({
            "pranaygupta.it27@jecrc.ac.in, IT",
            "pranay.gupta.it27@jecrc.ac.in, IT",
            "student.cse27@jecrc.ac.in, CSE",
            "student.ee27@jecrc.ac.in, EE",
            "a.b.c.csai26@jecrc.ac.in, CSAI",
            "student.aids27@jecrc.ac.in, AIDS",
            "Riya.AIDS27@JECRC.AC.IN, AIDS",
            "student.me25@jecrc.ac.in, ME",
            "student.ce28@jecrc.ac.in, CE",
            "student.ece27@jecrc.ac.in, ECE",
            "  Pranay.Gupta.IT27@JECRC.AC.IN  , IT",
            "riya_sharma.csai27@jecrc.ac.in, CSAI"
    })
    void resolvesJecrcFoundationEmailsForAllEightBranchesAndExtractsCanonicalCode(
            String email,
            DepartmentBranch expectedBranch
    ) {
        InstitutionalEmailPolicy.ResolvedIdentity identity =
                InstitutionalEmailPolicy.resolvePolicy(UserRole.STUDENT, email, false);
        assertThat(identity.institution()).isEqualTo(Institution.JECRC_FOUNDATION);
        assertThat(identity.branch()).isEqualTo(expectedBranch);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "student.ai27@jecrc.ac.in",
            "pranay.AI27@JECRC.AC.IN",
            "student.bca27@jecrc.ac.in",
            "student.civil27@jecrc.ac.in",
            "student.it@jecrc.ac.in",
            "student.it2@jecrc.ac.in",
            "student.it2027@jecrc.ac.in",
            "student@jecrc.ac.in",
            ".student.it27@jecrc.ac.in",
            "student..it27@jecrc.ac.in",
            "student.it27@sub.jecrc.ac.in"
    })
    void rejectsInvalidJecrcFoundationFormatsAndBranches(String email) {
        assertThatThrownBy(() -> InstitutionalEmailPolicy.resolveAndValidate(UserRole.STUDENT, email))
                .isInstanceOf(BadRequestException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "student@jecrcu.edu.in",
            "rahul.sharma@jecrcu.edu.in",
            "23bcon001@jecrcu.edu.in",
            "  Ananya.Jain@JECRCU.EDU.IN  "
    })
    void rejectsJecrcUniversityEmailsInPhase1FoundationOnlyMode(String email) {
        assertThatThrownBy(() -> InstitutionalEmailPolicy.resolveAndValidate(UserRole.STUDENT, email))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("currently disabled");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "student@jecrcu.edu.in",
            "rahul.sharma@jecrcu.edu.in",
            "23bcon001@jecrcu.edu.in",
            "john_doe+2027@jecrcu.edu.in",
            "  Ananya.Jain@JECRCU.EDU.IN  "
    })
    void preservesExtensibleJecrcUniversityResolutionWhenExplicitlyEnabled(String email) {
        InstitutionalEmailPolicy.ResolvedIdentity identity =
                InstitutionalEmailPolicy.resolvePolicy(UserRole.STUDENT, email, true);
        assertThat(identity.institution()).isEqualTo(Institution.JECRC_UNIVERSITY);
        assertThat(identity.branch()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "student@gmail.com",
            "student@yahoo.com",
            "student@college.edu",
            "student@jecrc.edu.in",
            "student@sub.jecrcu.edu.in",
            "bad..dot@jecrcu.edu.in"
    })
    void rejectsPersonalAndUnauthorizedDomainsForStudents(String email) {
        assertThatThrownBy(() -> InstitutionalEmailPolicy.resolvePolicy(UserRole.STUDENT, email, true))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void bypassesStudentDomainRestrictionsForCompanyAndAdminRoles() {
        assertThat(InstitutionalEmailPolicy.resolveAndValidate(UserRole.COMPANY, "recruiter@gmail.com"))
                .isNull();
        assertThat(InstitutionalEmailPolicy.resolveAndValidate(UserRole.SUPER_ADMIN, "tpo@college.edu"))
                .isNull();
        assertThat(InstitutionalEmailPolicy.resolveAndValidate(UserRole.BRANCH_ADMIN, "it.admin@college.edu"))
                .isNull();
    }

    @Test
    void officialBranchCatalog_containsExactEightBranchesWithoutIndependentAi() {
        assertThat(DepartmentBranch.values())
                .containsExactlyInAnyOrder(
                        DepartmentBranch.CSE,
                        DepartmentBranch.IT,
                        DepartmentBranch.CSAI,
                        DepartmentBranch.ME,
                        DepartmentBranch.CE,
                        DepartmentBranch.EE,
                        DepartmentBranch.AIDS,
                        DepartmentBranch.ECE
                );
        assertThat(DepartmentBranch.fromCode("AI")).isEmpty();
        assertThat(DepartmentBranch.fromCode("aids")).contains(DepartmentBranch.AIDS);
        assertThat(DepartmentBranch.fromCode("csai")).contains(DepartmentBranch.CSAI);
        assertThat(DepartmentBranch.CSE).isNotEqualTo(DepartmentBranch.CSAI);
        assertThat(DepartmentBranch.CSAI).isNotEqualTo(DepartmentBranch.AIDS);
    }
}
