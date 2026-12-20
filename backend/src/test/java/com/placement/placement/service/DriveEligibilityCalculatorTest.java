package com.placement.placement.service;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.placement.dto.DriveEligibilityResponse;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.PlacementDrive;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DriveEligibilityCalculatorTest {

    private final DriveEligibilityCalculator calculator = new DriveEligibilityCalculator();

    @Test
    void evaluate_returnsEligibleWhenAllAcademicBranchYearSkillAndWindowCriteriaPass() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 17, 15, 0);
        Student student = buildEligibleStudent();
        PlacementDrive drive = buildOpenDrive(now);

        DriveEligibilityResponse result = calculator.evaluate(student, drive, now);

        assertThat(result.isEligible()).isTrue();
        assertThat(result.isApplicationWindowOpen()).isTrue();
        assertThat(result.isVerificationPassed()).isTrue();
        assertThat(result.isPlacementStatusPassed()).isTrue();
        assertThat(result.isCgpaPassed()).isTrue();
        assertThat(result.isBacklogsPassed()).isTrue();
        assertThat(result.isBranchPassed()).isTrue();
        assertThat(result.isGraduationYearPassed()).isTrue();
        assertThat(result.isSkillsPassed()).isTrue();
        assertThat(result.getMatchedSkills()).containsExactlyInAnyOrder("Java", "Spring Boot");
        assertThat(result.getMissingSkills()).isEmpty();
        assertThat(result.getReasons()).isEmpty();
    }

    @Test
    void evaluate_rejectsWhenCgpaBacklogsBranchYearSkillsAndVerificationFail() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 17, 15, 0);
        Student student = buildEligibleStudent();
        student.setVerificationStatus(VerificationStatus.PENDING);
        student.setPlacementStatus(PlacementStatus.PLACED);
        student.setCgpa(new BigDecimal("6.80"));
        student.setActiveBacklogs(2);
        student.setBranch("MECH");
        student.setGraduationYear(2026);
        student.setSkills(Set.of("Java"));

        PlacementDrive drive = buildOpenDrive(now);
        drive.setApplicationOpeningDate(now.plusDays(1));

        DriveEligibilityResponse result = calculator.evaluate(student, drive, now);

        assertThat(result.isEligible()).isFalse();
        assertThat(result.isApplicationWindowOpen()).isFalse();
        assertThat(result.isVerificationPassed()).isFalse();
        assertThat(result.isPlacementStatusPassed()).isFalse();
        assertThat(result.isCgpaPassed()).isFalse();
        assertThat(result.isBacklogsPassed()).isFalse();
        assertThat(result.isBranchPassed()).isFalse();
        assertThat(result.isGraduationYearPassed()).isFalse();
        assertThat(result.isSkillsPassed()).isFalse();
        assertThat(result.getMissingSkills()).containsExactly("Spring Boot");
        assertThat(result.getReasons()).hasSize(8);
    }

    @Test
    void evaluate_passesSkillsAutomaticallyWhenDriveHasNoRequiredSkills() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 17, 15, 0);
        Student student = buildEligibleStudent();
        student.setSkills(Set.of());
        PlacementDrive drive = buildOpenDrive(now);
        drive.setRequiredSkills(Set.of());

        DriveEligibilityResponse result = calculator.evaluate(student, drive, now);

        assertThat(result.isEligible()).isTrue();
        assertThat(result.isSkillsPassed()).isTrue();
    }

    @Test
    void evaluate_rejectsDisabledCompanyEmptyBranchesAndRespectsCseVsCsaiAndUserBranch() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 17, 15, 0);
        Student student = buildEligibleStudent();
        User studentUser = new User();
        studentUser.setId(5L);
        studentUser.setEmail("aarav.csai27@jecrc.ac.in");
        studentUser.setRole(UserRole.STUDENT);
        studentUser.setBranch(DepartmentBranch.CSAI);
        student.setUser(studentUser);
        student.setBranch("CSE"); // stale Student.branch must be overridden by User.branch=CSAI

        PlacementDrive cseOnlyDrive = buildOpenDrive(now);
        cseOnlyDrive.setEligibleBranches(Set.of("CSE"));
        DriveEligibilityResponse crossBranch = calculator.evaluate(student, cseOnlyDrive, now);
        assertThat(crossBranch.isEligible()).isFalse();
        assertThat(crossBranch.isBranchPassed()).isFalse();

        PlacementDrive emptyBranchesDrive = buildOpenDrive(now);
        emptyBranchesDrive.setEligibleBranches(Set.of());
        DriveEligibilityResponse emptyBranches = calculator.evaluate(student, emptyBranchesDrive, now);
        assertThat(emptyBranches.isEligible()).isFalse();
        assertThat(emptyBranches.isBranchPassed()).isFalse();

        PlacementDrive csaiDrive = buildOpenDrive(now);
        csaiDrive.setEligibleBranches(Set.of("CSAI"));
        csaiDrive.getCompany().getUser().setEnabled(false);
        DriveEligibilityResponse disabledCo = calculator.evaluate(student, csaiDrive, now);
        assertThat(disabledCo.isEligible()).isFalse();
        assertThat(disabledCo.getReasons()).anyMatch(r -> r.contains("disabled"));

        csaiDrive.getCompany().getUser().setEnabled(true);
        assertThat(calculator.evaluate(student, csaiDrive, now).isEligible()).isTrue();
    }

    private Student buildEligibleStudent() {
        Student student = new Student();
        student.setId(1L);
        student.setVerificationStatus(VerificationStatus.VERIFIED);
        student.setPlacementStatus(PlacementStatus.UNPLACED);
        student.setCgpa(new BigDecimal("8.50"));
        student.setActiveBacklogs(0);
        student.setBranch("cse");
        student.setGraduationYear(2027);
        student.setSkills(Set.of("java", "Spring Boot", "MySQL"));
        return student;
    }

    private PlacementDrive buildOpenDrive(LocalDateTime now) {
        User companyUser = new User();
        companyUser.setId(99L);
        companyUser.setEmail("hr@acme.com");
        companyUser.setRole(UserRole.COMPANY);
        companyUser.setEnabled(true);

        Company company = new Company();
        company.setId(10L);
        company.setUser(companyUser);
        company.setCompanyName("Acme Corp");
        company.setVerificationStatus(CompanyVerificationStatus.VERIFIED);

        PlacementDrive drive = new PlacementDrive();
        drive.setId(20L);
        drive.setCompany(company);
        drive.setJobTitle("Backend Engineer");
        drive.setMinCgpa(new BigDecimal("7.50"));
        drive.setMaxActiveBacklogs(0);
        drive.setEligibleBranches(Set.of("CSE", "IT"));
        drive.setEligibleGraduationYears(Set.of(2027));
        drive.setRequiredSkills(Set.of("Java", "Spring Boot"));
        drive.setStatus(DriveStatus.OPEN);
        drive.setApplicationOpeningDate(now.minusHours(2));
        drive.setApplicationClosingDate(now.plusDays(5));
        return drive;
    }
}
