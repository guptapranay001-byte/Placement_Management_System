package com.placement.offer.repository;

import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.entity.RecruiterInfo;
import com.placement.company.repository.CompanyRepository;
import com.placement.offer.entity.Offer;
import com.placement.offer.entity.OfferStatus;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ActiveProfiles("test")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class OfferRepositoryIntegrationTest {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private StudentRepository studentRepository;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private PlacementDriveRepository driveRepository;
    @Autowired
    private ApplicationRepository applicationRepository;
    @Autowired
    private OfferRepository offerRepository;

    @Test
    void filtersOffersAcrossAdminCompanyAndStudentHidingDraftsFromStudents() {
        Student studentA = createStudent("a.offer@college.edu", "Ishita Verma", "23BCON601");
        Student studentB = createStudent("b.offer@college.edu", "Rohan Kapoor", "23BCON602");

        Company acme = createCompany("hr@acme-offer.com", "Acme Offer");
        Company beta = createCompany("hr@beta-offer.com", "Beta Offer");

        PlacementDrive acmeDrive = createDrive(acme, "Backend Eng", EmploymentType.FULL_TIME);
        PlacementDrive betaDrive = createDrive(beta, "Intern Eng", EmploymentType.INTERNSHIP);

        Application appA1 = createApplication(studentA, acmeDrive);
        Application appA2 = createApplication(studentA, betaDrive);
        Application appB1 = createApplication(studentB, acmeDrive);

        LocalDateTime now = LocalDateTime.now();

        Offer pendingAcme = buildOffer(appA1, "Backend Eng", EmploymentType.FULL_TIME,
                new BigDecimal("18.50"), OfferStatus.PENDING, now.minusHours(1), now.plusDays(7));
        Offer draftBeta = buildOffer(appA2, "Intern Eng", EmploymentType.INTERNSHIP,
                new BigDecimal("9.00"), OfferStatus.DRAFT, null, now.plusDays(7));
        Offer acceptedAcme = buildOffer(appB1, "Backend Eng", EmploymentType.FULL_TIME,
                new BigDecimal("20.00"), OfferStatus.ACCEPTED, now.minusDays(1), now.plusDays(5));

        offerRepository.saveAllAndFlush(List.of(pendingAcme, draftBeta, acceptedAcme));

        // Student view excludes DRAFT offers
        Page<Offer> studentAOffers = offerRepository.findAll(
                OfferSpecifications.filterForStudent(studentA.getId(), null, now),
                PageRequest.of(0, 10)
        );
        assertThat(studentAOffers.getTotalElements()).isEqualTo(1);
        assertThat(studentAOffers.getContent().get(0).getId()).isEqualTo(pendingAcme.getId());

        // Company isolation & CTC / release / search filter
        Page<Offer> acmeFiltered = offerRepository.findAll(
                OfferSpecifications.filterForCompany(
                        acme.getId(), acmeDrive.getId(), OfferStatus.ACCEPTED, EmploymentType.FULL_TIME,
                        new BigDecimal("19.00"), new BigDecimal("22.00"),
                        now.minusDays(2), now, now.plusDays(1), now.plusDays(10), "rohan", now
                ),
                PageRequest.of(0, 10)
        );
        assertThat(acmeFiltered.getTotalElements()).isEqualTo(1);
        assertThat(acmeFiltered.getContent().get(0).getId()).isEqualTo(acceptedAcme.getId());

        // Admin filters
        Page<Offer> adminFiltered = offerRepository.findAll(
                OfferSpecifications.filterForAdmin(
                        studentA.getId(), beta.getId(), null, OfferStatus.DRAFT, null,
                        null, null, null, null, null, null, "ishita", now
                ),
                PageRequest.of(0, 10)
        );
        assertThat(adminFiltered.getTotalElements()).isEqualTo(1);

        // Lock & existence helpers
        assertThat(studentRepository.findByIdForUpdate(studentA.getId())).isPresent();
        assertThat(offerRepository.findStudentIdByOfferId(pendingAcme.getId())).contains(studentA.getId());
        assertThat(offerRepository.lockOfferById(pendingAcme.getId())).isPresent();
        assertThat(offerRepository.existsByApplicationStudentIdAndStatus(studentB.getId(), OfferStatus.ACCEPTED)).isTrue();
    }

    @Test
    void expireOverduePendingOffers_updatesOnlyPendingAtOrAfterDeadlineAndLeavesOtherStatusesIntact() {
        Student student = createStudent("exp.offer@college.edu", "Meera Seth", "23BCON605");
        Company acme = createCompany("hr@exp-offer.com", "Expiry Corp");

        LocalDateTime referenceNow = LocalDateTime.of(2026, 12, 20, 12, 0, 0);

        Offer pendingBeforeExpiry = buildOffer(
                createApplication(student, createDrive(acme, "Role Future", EmploymentType.FULL_TIME)),
                "Role Future", EmploymentType.FULL_TIME, new BigDecimal("15.00"),
                OfferStatus.PENDING, referenceNow.minusDays(1), referenceNow.plusSeconds(1)
        );
        Offer pendingAtDeadline = buildOffer(
                createApplication(student, createDrive(acme, "Role Exact", EmploymentType.FULL_TIME)),
                "Role Exact", EmploymentType.FULL_TIME, new BigDecimal("15.00"),
                OfferStatus.PENDING, referenceNow.minusDays(1), referenceNow
        );
        Offer pendingPastExpiry = buildOffer(
                createApplication(student, createDrive(acme, "Role Past", EmploymentType.FULL_TIME)),
                "Role Past", EmploymentType.FULL_TIME, new BigDecimal("15.00"),
                OfferStatus.PENDING, referenceNow.minusDays(2), referenceNow.minusHours(1)
        );
        Offer acceptedPastExpiry = buildOffer(
                createApplication(student, createDrive(acme, "Role Accepted", EmploymentType.FULL_TIME)),
                "Role Accepted", EmploymentType.FULL_TIME, new BigDecimal("15.00"),
                OfferStatus.ACCEPTED, referenceNow.minusDays(2), referenceNow.minusHours(1)
        );
        Offer rejectedPastExpiry = buildOffer(
                createApplication(student, createDrive(acme, "Role Rejected", EmploymentType.FULL_TIME)),
                "Role Rejected", EmploymentType.FULL_TIME, new BigDecimal("15.00"),
                OfferStatus.REJECTED, referenceNow.minusDays(2), referenceNow.minusHours(1)
        );
        Offer withdrawnPastExpiry = buildOffer(
                createApplication(student, createDrive(acme, "Role Withdrawn", EmploymentType.FULL_TIME)),
                "Role Withdrawn", EmploymentType.FULL_TIME, new BigDecimal("15.00"),
                OfferStatus.WITHDRAWN, referenceNow.minusDays(2), referenceNow.minusHours(1)
        );
        Offer draftPastExpiry = buildOffer(
                createApplication(student, createDrive(acme, "Role Draft", EmploymentType.FULL_TIME)),
                "Role Draft", EmploymentType.FULL_TIME, new BigDecimal("15.00"),
                OfferStatus.DRAFT, null, referenceNow.minusHours(1)
        );

        offerRepository.saveAllAndFlush(List.of(
                pendingBeforeExpiry,
                pendingAtDeadline,
                pendingPastExpiry,
                acceptedPastExpiry,
                rejectedPastExpiry,
                withdrawnPastExpiry,
                draftPastExpiry
        ));

        // Before bulk update runs, specification status filters already distinguish expired vs active PENDING
        Page<Offer> activePendingSpec = offerRepository.findAll(
                OfferSpecifications.filterForAdmin(
                        null, acme.getId(), null, OfferStatus.PENDING, null,
                        null, null, null, null, null, null, null, referenceNow
                ),
                PageRequest.of(0, 10)
        );
        assertThat(activePendingSpec.getTotalElements()).isEqualTo(1);
        assertThat(activePendingSpec.getContent().get(0).getId()).isEqualTo(pendingBeforeExpiry.getId());

        Page<Offer> effectiveExpiredSpec = offerRepository.findAll(
                OfferSpecifications.filterForAdmin(
                        null, acme.getId(), null, OfferStatus.EXPIRED, null,
                        null, null, null, null, null, null, null, referenceNow
                ),
                PageRequest.of(0, 10)
        );
        assertThat(effectiveExpiredSpec.getTotalElements()).isEqualTo(2);

        // Execute bulk scheduler update
        int updatedCount = offerRepository.expireOverduePendingOffers(referenceNow);
        assertThat(updatedCount).isEqualTo(2);

        assertThat(offerRepository.findById(pendingBeforeExpiry.getId()).orElseThrow().getStatus())
                .isEqualTo(OfferStatus.PENDING);
        assertThat(offerRepository.findById(pendingAtDeadline.getId()).orElseThrow().getStatus())
                .isEqualTo(OfferStatus.EXPIRED);
        assertThat(offerRepository.findById(pendingPastExpiry.getId()).orElseThrow().getStatus())
                .isEqualTo(OfferStatus.EXPIRED);
        assertThat(offerRepository.findById(acceptedPastExpiry.getId()).orElseThrow().getStatus())
                .isEqualTo(OfferStatus.ACCEPTED);
        assertThat(offerRepository.findById(rejectedPastExpiry.getId()).orElseThrow().getStatus())
                .isEqualTo(OfferStatus.REJECTED);
        assertThat(offerRepository.findById(withdrawnPastExpiry.getId()).orElseThrow().getStatus())
                .isEqualTo(OfferStatus.WITHDRAWN);
        assertThat(offerRepository.findById(draftPastExpiry.getId()).orElseThrow().getStatus())
                .isEqualTo(OfferStatus.DRAFT);
    }

    @Test
    void enforcesUniqueApplicationConstraintOnOffersTable() {
        Student student = createStudent("uniq.offer@college.edu", "Kavya Nair", "23BCON609");
        Company acme = createCompany("hr@uniq-offer.com", "Unique Offer Co");
        PlacementDrive drive = createDrive(acme, "SDE 1", EmploymentType.FULL_TIME);
        Application app = createApplication(student, drive);

        Offer first = buildOffer(app, "SDE 1", EmploymentType.FULL_TIME,
                new BigDecimal("15.00"), OfferStatus.DRAFT, null, LocalDateTime.now().plusDays(5));
        offerRepository.saveAndFlush(first);

        Offer duplicate = buildOffer(app, "SDE 1", EmploymentType.FULL_TIME,
                new BigDecimal("16.00"), OfferStatus.DRAFT, null, LocalDateTime.now().plusDays(5));
        assertThatThrownBy(() -> offerRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Offer buildOffer(
            Application app,
            String title,
            EmploymentType employmentType,
            BigDecimal ctc,
            OfferStatus status,
            LocalDateTime releaseDate,
            LocalDateTime expiryDate
    ) {
        Offer o = new Offer();
        o.setApplication(app);
        o.setJobTitle(title);
        o.setEmploymentType(employmentType);
        o.setWorkLocation("Bengaluru");
        o.setCtcLpa(ctc);
        o.setOfferReleaseDate(releaseDate);
        o.setOfferExpiryDate(expiryDate);
        o.setExpectedJoiningDate(LocalDate.now().plusDays(30));
        o.setStatus(status);
        return o;
    }

    private Application createApplication(Student student, PlacementDrive drive) {
        Application app = new Application();
        app.setStudent(student);
        app.setDrive(drive);
        app.setStatus(ApplicationStatus.SELECTED);
        return applicationRepository.save(app);
    }

    private Student createStudent(String email, String fullName, String enrollment) {
        User user = new User();
        user.setFullName(fullName);
        user.setEmail(email);
        user.setPassword("hashed");
        user.setRole(UserRole.STUDENT);
        user.setEnabled(true);
        User saved = userRepository.save(user);

        Student student = new Student();
        student.setUser(saved);
        student.setCollegeName("JECRC");
        student.setCourse("B.Tech");
        student.setBranch("CSE");
        student.setEnrollmentNumber(enrollment);
        student.setCurrentSemester(7);
        student.setGraduationYear(2027);
        student.setCgpa(new BigDecimal("8.80"));
        student.setActiveBacklogs(0);
        student.setVerificationStatus(VerificationStatus.VERIFIED);
        student.setPlacementStatus(PlacementStatus.UNPLACED);
        return studentRepository.save(student);
    }

    private Company createCompany(String email, String name) {
        User user = new User();
        user.setFullName(name + " HR");
        user.setEmail(email);
        user.setPassword("hashed");
        user.setRole(UserRole.COMPANY);
        user.setEnabled(true);
        User saved = userRepository.save(user);

        Company company = new Company();
        company.setUser(saved);
        company.setCompanyName(name);
        company.setIndustry("Software");
        company.setLocation("Bengaluru");
        company.setCompanySize(CompanySize.MEDIUM_201_1000);
        company.setContactEmail(email);
        company.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        company.setRecruiterInfo(new RecruiterInfo("Recruiter", "Lead", email, null, null));
        return companyRepository.save(company);
    }

    private PlacementDrive createDrive(Company company, String title, EmploymentType type) {
        LocalDateTime now = LocalDateTime.now();
        PlacementDrive drive = new PlacementDrive();
        drive.setCompany(company);
        drive.setJobTitle(title);
        drive.setJobDescription("Build backend services");
        drive.setJobLocation("Bengaluru");
        drive.setWorkMode(WorkMode.HYBRID);
        drive.setEmploymentType(type);
        drive.setCtcLpa(new BigDecimal("15.00"));
        drive.setMinCgpa(new BigDecimal("7.50"));
        drive.setMaxActiveBacklogs(0);
        drive.setVacancies(5);
        drive.setApplicationOpeningDate(now.minusDays(1));
        drive.setApplicationClosingDate(now.plusDays(10));
        drive.setStatus(DriveStatus.OPEN);
        return driveRepository.save(drive);
    }
}
