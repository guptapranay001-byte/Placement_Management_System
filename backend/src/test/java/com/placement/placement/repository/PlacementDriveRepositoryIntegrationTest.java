package com.placement.placement.repository;

import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.company.entity.*;
import com.placement.company.repository.CompanyRepository;
import com.placement.placement.entity.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class PlacementDriveRepositoryIntegrationTest {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private PlacementDriveRepository driveRepository;

    @Test
    void filtersOpenAndAdminDrivesAccuratelyAcrossBranchesYearsAndWindows() {
        Company verified = saveCompany("verified@acme.com", "Acme Corp", CompanyVerificationStatus.VERIFIED);
        Company pending = saveCompany("pending@beta.com", "Beta Labs", CompanyVerificationStatus.PENDING);

        LocalDateTime now = LocalDateTime.now();

        PlacementDrive openDrive = buildDrive(verified, "Backend Engineer", DriveStatus.OPEN,
                now.minusHours(2), now.plusDays(5), Set.of("CSE", "IT"), Set.of(2027));
        PlacementDrive draftDrive = buildDrive(verified, "Draft Role", DriveStatus.DRAFT,
                now.minusHours(2), now.plusDays(5), Set.of("CSE"), Set.of(2027));
        PlacementDrive expiredDrive = buildDrive(verified, "Expired Role", DriveStatus.OPEN,
                now.minusDays(5), now.minusHours(1), Set.of("CSE"), Set.of(2027));
        PlacementDrive unverifiedCompanyDrive = buildDrive(pending, "Unverified Role", DriveStatus.OPEN,
                now.minusHours(2), now.plusDays(5), Set.of("CSE"), Set.of(2027));

        driveRepository.saveAllAndFlush(java.util.List.of(openDrive, draftDrive, expiredDrive, unverifiedCompanyDrive));

        Page<PlacementDrive> studentVisible = driveRepository.findAll(
                PlacementDriveSpecifications.filterOpenForStudents(
                        now, WorkMode.HYBRID, EmploymentType.FULL_TIME, "cse", 2027, "acme"
                ),
                PageRequest.of(0, 10)
        );
        assertThat(studentVisible.getTotalElements()).isEqualTo(1);
        assertThat(studentVisible.getContent().get(0).getJobTitle()).isEqualTo("Backend Engineer");

        Page<PlacementDrive> adminFiltered = driveRepository.findAll(
                PlacementDriveSpecifications.filterForAdmin(
                        verified.getId(), null, null, null, "CSE", 2027, new BigDecimal("10.00"), null
                ),
                PageRequest.of(0, 10)
        );
        assertThat(adminFiltered.getTotalElements()).isEqualTo(3);
    }

    @Test
    void closeExpiredOpenDrives_transitionsOnlyExpiredOpenDrivesAndIsIdempotent() {
        Company verified = saveCompany("closure@acme.com", "Closure Corp", CompanyVerificationStatus.VERIFIED);
        LocalDateTime now = LocalDateTime.now();

        PlacementDrive expiredOpen = driveRepository.saveAndFlush(buildDrive(
                verified, "Expired Open", DriveStatus.OPEN, now.minusDays(5), now.minusMinutes(10), Set.of("IT"), Set.of(2027)
        ));
        PlacementDrive futureOpen = driveRepository.saveAndFlush(buildDrive(
                verified, "Future Open", DriveStatus.OPEN, now.minusDays(1), now.plusDays(3), Set.of("IT"), Set.of(2027)
        ));
        PlacementDrive expiredDraft = driveRepository.saveAndFlush(buildDrive(
                verified, "Expired Draft", DriveStatus.DRAFT, now.minusDays(5), now.minusMinutes(10), Set.of("IT"), Set.of(2027)
        ));
        PlacementDrive expiredCompleted = driveRepository.saveAndFlush(buildDrive(
                verified, "Expired Completed", DriveStatus.COMPLETED, now.minusDays(5), now.minusMinutes(10), Set.of("IT"), Set.of(2027)
        ));
        PlacementDrive expiredCancelled = driveRepository.saveAndFlush(buildDrive(
                verified, "Expired Cancelled", DriveStatus.CANCELLED, now.minusDays(5), now.minusMinutes(10), Set.of("IT"), Set.of(2027)
        ));

        int closedFirstRun = driveRepository.closeExpiredOpenDrives(now);
        assertThat(closedFirstRun).isEqualTo(1);
        assertThat(driveRepository.findById(expiredOpen.getId()).orElseThrow().getStatus()).isEqualTo(DriveStatus.CLOSED);
        assertThat(driveRepository.findById(futureOpen.getId()).orElseThrow().getStatus()).isEqualTo(DriveStatus.OPEN);
        assertThat(driveRepository.findById(expiredDraft.getId()).orElseThrow().getStatus()).isEqualTo(DriveStatus.DRAFT);
        assertThat(driveRepository.findById(expiredCompleted.getId()).orElseThrow().getStatus()).isEqualTo(DriveStatus.COMPLETED);
        assertThat(driveRepository.findById(expiredCancelled.getId()).orElseThrow().getStatus()).isEqualTo(DriveStatus.CANCELLED);

        int closedSecondRun = driveRepository.closeExpiredOpenDrives(now.plusMinutes(1));
        assertThat(closedSecondRun).isZero();
    }

    private Company saveCompany(String email, String name, CompanyVerificationStatus status) {
        User user = new User();
        user.setFullName(name + " HR");
        user.setEmail(email);
        user.setPassword("hashed");
        user.setRole(UserRole.COMPANY);
        user.setEnabled(true);
        User savedUser = userRepository.save(user);

        Company company = new Company();
        company.setUser(savedUser);
        company.setCompanyName(name);
        company.setIndustry("Software");
        company.setLocation("Bengaluru");
        company.setCompanySize(CompanySize.MEDIUM_201_1000);
        company.setContactEmail(email);
        company.setVerificationStatus(status);
        company.setRecruiterInfo(new RecruiterInfo("Recruiter", "Lead", email, null, null));
        return companyRepository.save(company);
    }

    private PlacementDrive buildDrive(
            Company company,
            String title,
            DriveStatus status,
            LocalDateTime opening,
            LocalDateTime closing,
            Set<String> branches,
            Set<Integer> gradYears
    ) {
        PlacementDrive drive = new PlacementDrive();
        drive.setCompany(company);
        drive.setJobTitle(title);
        drive.setJobDescription("Full-stack engineering position for campus graduates.");
        drive.setJobLocation("Bengaluru");
        drive.setWorkMode(WorkMode.HYBRID);
        drive.setEmploymentType(EmploymentType.FULL_TIME);
        drive.setCtcLpa(new BigDecimal("12.00"));
        drive.setMinCgpa(new BigDecimal("7.50"));
        drive.setMaxActiveBacklogs(0);
        drive.setEligibleBranches(branches);
        drive.setEligibleGraduationYears(gradYears);
        drive.setRequiredSkills(Set.of("Java"));
        drive.setVacancies(10);
        drive.setApplicationOpeningDate(opening);
        drive.setApplicationClosingDate(closing);
        drive.setStatus(status);
        return drive;
    }
}
