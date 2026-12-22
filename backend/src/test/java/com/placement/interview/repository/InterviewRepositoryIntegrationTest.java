package com.placement.interview.repository;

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
import com.placement.interview.entity.*;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class InterviewRepositoryIntegrationTest {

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
    private InterviewRepository interviewRepository;

    @Test
    void supportsDuplicateRoundExclusionForCancelledAndScopedFiltering() {
        Student studentA = createStudent("a.intv@college.edu", "Ishita Verma", "23BCON701");
        Student studentB = createStudent("b.intv@college.edu", "Rohan Kapoor", "23BCON702");

        Company acme = createCompany("hr@acme-intv.com", "Acme Intv");
        Company beta = createCompany("hr@beta-intv.com", "Beta Intv");

        PlacementDrive acmeDrive = createDrive(acme, "SDE 1");
        PlacementDrive betaDrive = createDrive(beta, "Cloud Eng");

        Application appA = createApplication(studentA, acmeDrive);
        Application appABeta = createApplication(studentA, betaDrive);
        Application appB = createApplication(studentB, acmeDrive);

        LocalDateTime now = LocalDateTime.now();

        Interview cancelledRound1 = buildInterview(appA, "Round 1 Cancelled", 1,
                InterviewType.TECHNICAL, InterviewMode.ONLINE, now.plusDays(1), InterviewStatus.CANCELLED);
        Interview activeRound1 = buildInterview(appA, "Round 1 Reattempt", 1,
                InterviewType.TECHNICAL, InterviewMode.ONLINE, now.plusDays(2), InterviewStatus.SCHEDULED);
        Interview betaRound1 = buildInterview(appABeta, "Beta Screening", 1,
                InterviewType.HR, InterviewMode.OFFLINE, now.plusDays(3), InterviewStatus.RESCHEDULED);
        Interview studentBRound1 = buildInterview(appB, "Tech R1", 1,
                InterviewType.CODING, InterviewMode.ONLINE, now.plusDays(4), InterviewStatus.COMPLETED);

        interviewRepository.saveAllAndFlush(List.of(cancelledRound1, activeRound1, betaRound1, studentBRound1));

        List<InterviewStatus> blocking = List.of(
                InterviewStatus.SCHEDULED, InterviewStatus.RESCHEDULED, InterviewStatus.COMPLETED
        );
        assertThat(interviewRepository.existsDuplicateRound(appA.getId(), 1, blocking, null)).isTrue();
        assertThat(interviewRepository.existsDuplicateRound(appA.getId(), 1, blocking, activeRound1.getId())).isFalse();
        assertThat(interviewRepository.existsDuplicateRound(appA.getId(), 2, blocking, null)).isFalse();

        // Student conflict query returns only active (SCHEDULED/RESCHEDULED) interviews
        List<Interview> activeForA = interviewRepository.findActiveInterviewsForStudent(
                studentA.getId(),
                List.of(InterviewStatus.SCHEDULED, InterviewStatus.RESCHEDULED),
                null
        );
        assertThat(activeForA).hasSize(2);

        // Company isolation & filters
        Page<Interview> acmeOnly = interviewRepository.findAll(
                InterviewSpecifications.filterForCompany(
                        acme.getId(), null, acmeDrive.getId(), InterviewStatus.SCHEDULED,
                        InterviewType.TECHNICAL, InterviewMode.ONLINE,
                        now, now.plusDays(5), "ishita"
                ),
                PageRequest.of(0, 10)
        );
        assertThat(acmeOnly.getTotalElements()).isEqualTo(1);
        assertThat(acmeOnly.getContent().get(0).getId()).isEqualTo(activeRound1.getId());

        // Admin filters across companies
        Page<Interview> adminSearch = interviewRepository.findAll(
                InterviewSpecifications.filterForAdmin(
                        null, studentA.getId(), null, null, null, null, null, null, null, "a.intv@college.edu", null
                ),
                PageRequest.of(0, 10)
        );
        assertThat(adminSearch.getTotalElements()).isEqualTo(3);

        // Student scope
        Page<Interview> studentBScope = interviewRepository.findAll(
                InterviewSpecifications.filterForStudent(studentB.getId(), null, null, null),
                PageRequest.of(0, 10)
        );
        assertThat(studentBScope.getTotalElements()).isEqualTo(1);
    }

    private Interview buildInterview(
            Application app,
            String roundName,
            int roundNumber,
            InterviewType type,
            InterviewMode mode,
            LocalDateTime scheduledAt,
            InterviewStatus status
    ) {
        Interview interview = new Interview();
        interview.setApplication(app);
        interview.setRoundName(roundName);
        interview.setRoundNumber(roundNumber);
        interview.setInterviewType(type);
        interview.setInterviewMode(mode);
        interview.setScheduledAt(scheduledAt);
        interview.setDurationMinutes(60);
        interview.setMeetingLink(mode == InterviewMode.ONLINE ? "https://meet.example.com/room" : null);
        interview.setInterviewLocation(mode == InterviewMode.OFFLINE ? "Campus Block C" : null);
        interview.setInterviewerName("Panel Lead");
        interview.setInterviewerEmail("panel@company.com");
        interview.setStatus(status);
        return interview;
    }

    private Application createApplication(Student student, PlacementDrive drive) {
        Application app = new Application();
        app.setStudent(student);
        app.setDrive(drive);
        app.setStatus(ApplicationStatus.SHORTLISTED);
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
        student.setCgpa(new BigDecimal("8.50"));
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
        company.setLocation("Jaipur");
        company.setCompanySize(CompanySize.MEDIUM_201_1000);
        company.setContactEmail(email);
        company.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        company.setRecruiterInfo(new RecruiterInfo("Recruiter", "Lead", email, null, null));
        return companyRepository.save(company);
    }

    private PlacementDrive createDrive(Company company, String title) {
        LocalDateTime now = LocalDateTime.now();
        PlacementDrive drive = new PlacementDrive();
        drive.setCompany(company);
        drive.setJobTitle(title);
        drive.setJobDescription("Build backend services");
        drive.setJobLocation("Bengaluru");
        drive.setWorkMode(WorkMode.HYBRID);
        drive.setEmploymentType(EmploymentType.FULL_TIME);
        drive.setCtcLpa(new BigDecimal("12.00"));
        drive.setMinCgpa(new BigDecimal("7.00"));
        drive.setMaxActiveBacklogs(0);
        drive.setVacancies(5);
        drive.setApplicationOpeningDate(now.minusDays(1));
        drive.setApplicationClosingDate(now.plusDays(10));
        drive.setStatus(DriveStatus.OPEN);
        return driveRepository.save(drive);
    }
}
