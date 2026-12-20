package com.placement.application.repository;

import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanySize;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.entity.RecruiterInfo;
import com.placement.company.repository.CompanyRepository;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.resume.entity.Resume;
import com.placement.resume.repository.ResumeRepository;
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
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ActiveProfiles("test")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ApplicationRepositoryIntegrationTest {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private StudentRepository studentRepository;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private PlacementDriveRepository driveRepository;
    @Autowired
    private ResumeRepository resumeRepository;
    @Autowired
    private ApplicationRepository applicationRepository;

    @Test
    void enforcesUniqueConstraintAndSupportsRoleScopedSpecificationFiltering() {
        Student cseStudent = createStudent("ishita.repo@college.edu", "Ishita Verma", "23BCON901", "CSE", 2027);
        Student itStudent = createStudent("arjun.repo@college.edu", "Arjun Mehta", "23BCON902", "IT", 2028);

        Company acme = createCompany("hr@acme-repo.com", "Acme Repo");
        Company beta = createCompany("hr@beta-repo.com", "Beta Repo");

        PlacementDrive acmeDrive = createDrive(acme, "SDE 1");
        PlacementDrive betaDrive = createDrive(beta, "Analyst");

        Resume resume = new Resume();
        resume.setStudent(cseStudent);
        resume.setOriginalFilename("Ishita_CV.pdf");
        resume.setStorageFilename("rand-1.pdf");
        resume.setStorageKey("student-" + cseStudent.getId() + "/rand-1.pdf");
        resume.setFileSize(2048L);
        resume.setContentType("application/pdf");
        resume.setVersionNumber(1);
        resume.setActive(true);
        resumeRepository.saveAndFlush(resume);

        Application app1 = new Application();
        app1.setStudent(cseStudent);
        app1.setDrive(acmeDrive);
        app1.setResume(resume);
        app1.setStatus(ApplicationStatus.SHORTLISTED);
        applicationRepository.saveAndFlush(app1);

        Application app2 = new Application();
        app2.setStudent(itStudent);
        app2.setDrive(betaDrive);
        app2.setStatus(ApplicationStatus.APPLIED);
        applicationRepository.saveAndFlush(app2);

        // Admin filter across company, branch, graduationYear, status, search
        Page<Application> adminResults = applicationRepository.findAll(
                ApplicationSpecifications.filterForAdmin(
                        null, null, acme.getId(), ApplicationStatus.SHORTLISTED, "cse", 2027,
                        LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(1), "ishita"
                ),
                PageRequest.of(0, 10)
        );
        assertThat(adminResults.getTotalElements()).isEqualTo(1);
        assertThat(adminResults.getContent().get(0).getResume().getOriginalFilename()).isEqualTo("Ishita_CV.pdf");

        // Company isolation: Acme must not see Beta's application
        Page<Application> companyResults = applicationRepository.findAll(
                ApplicationSpecifications.filterForCompany(
                        acme.getId(), null, null, null, null, null, null, null
                ),
                PageRequest.of(0, 10)
        );
        assertThat(companyResults.getTotalElements()).isEqualTo(1);
        assertThat(companyResults.getContent().get(0).getDrive().getId()).isEqualTo(acmeDrive.getId());

        // Student isolation
        Page<Application> studentResults = applicationRepository.findAll(
                ApplicationSpecifications.filterForStudent(itStudent.getId(), ApplicationStatus.APPLIED, null),
                PageRequest.of(0, 10)
        );
        assertThat(studentResults.getTotalElements()).isEqualTo(1);
        assertThat(studentResults.getContent().get(0).getStudent().getId()).isEqualTo(itStudent.getId());
    }

    @Test
    void enforcesUniqueStudentDriveConstraintAtDatabaseLevel() {
        Student cseStudent = createStudent("dup.repo@college.edu", "Dup Student", "23BCON909", "CSE", 2027);
        Company acme = createCompany("hr@dup-repo.com", "Dup Repo");
        PlacementDrive acmeDrive = createDrive(acme, "SDE 1");

        Application first = new Application();
        first.setStudent(cseStudent);
        first.setDrive(acmeDrive);
        first.setStatus(ApplicationStatus.APPLIED);
        applicationRepository.saveAndFlush(first);

        Application duplicate = new Application();
        duplicate.setStudent(cseStudent);
        duplicate.setDrive(acmeDrive);
        duplicate.setStatus(ApplicationStatus.APPLIED);
        assertThatThrownBy(() -> applicationRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Student createStudent(String email, String fullName, String enrollment, String branch, int gradYear) {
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
        student.setBranch(branch);
        student.setEnrollmentNumber(enrollment);
        student.setCurrentSemester(7);
        student.setGraduationYear(gradYear);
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
