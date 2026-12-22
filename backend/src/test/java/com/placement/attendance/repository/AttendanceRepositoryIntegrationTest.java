package com.placement.attendance.repository;

import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.attendance.entity.Attendance;
import com.placement.attendance.entity.AttendanceStatus;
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
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
import jakarta.persistence.Tuple;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ActiveProfiles("test")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class AttendanceRepositoryIntegrationTest {

    @Autowired
    private AttendanceRepository attendanceRepository;
    @Autowired
    private ApplicationRepository applicationRepository;
    @Autowired
    private StudentRepository studentRepository;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private PlacementDriveRepository driveRepository;
    @Autowired
    private UserRepository userRepository;

    @Test
    void uniqueApplicationConstraint_preventsDuplicateAttendanceRecord() {
        User admin = saveUser("Admin Att", "admin.att@college.edu", UserRole.SUPER_ADMIN);
        Student s1 = saveStudent("s1.att@college.edu", "S1", "23BCON401");
        Company c1 = saveCompany("hr@c1-att.com", "ABC Tech");
        PlacementDrive drive = saveDrive(c1, "Java Dev", DriveStatus.OPEN);
        Application app = saveApp(s1, drive, ApplicationStatus.APPLIED);

        Attendance first = new Attendance();
        first.setApplication(app);
        first.setAttendanceStatus(AttendanceStatus.PRESENT);
        first.setMarkedBy(admin);
        attendanceRepository.saveAndFlush(first);

        Attendance duplicate = new Attendance();
        duplicate.setApplication(app);
        duplicate.setAttendanceStatus(AttendanceStatus.ABSENT);
        duplicate.setMarkedBy(admin);
        assertThatThrownBy(() -> attendanceRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void summaryQueriesAndSpecifications_computeDriveAndStudentCountsAccurately() {
        User admin = saveUser("Admin Query", "admin.q.att@college.edu", UserRole.SUPER_ADMIN);
        Student s1 = saveStudent("s1.q.att@college.edu", "S1", "23BCON402");
        Student s2 = saveStudent("s2.q.att@college.edu", "S2", "23BCON403");
        Student s3 = saveStudent("s3.q.att@college.edu", "S3", "23BCON404");
        Student s4 = saveStudent("s4.q.att@college.edu", "S4", "23BCON405");

        Company c1 = saveCompany("hr@c2-att.com", "XYZ Corp");
        PlacementDrive drive1 = saveDrive(c1, "SDE", DriveStatus.COMPLETED);
        PlacementDrive drive2 = saveDrive(c1, "QA", DriveStatus.OPEN);
        PlacementDrive drive3 = saveDrive(c1, "DevOps", DriveStatus.OPEN);

        Application a1 = saveApp(s1, drive1, ApplicationStatus.SELECTED);
        Application a2 = saveApp(s2, drive1, ApplicationStatus.REJECTED);  // historical attendance preserved, excluded from summary
        Application a3 = saveApp(s3, drive1, ApplicationStatus.WITHDRAWN); // excluded from summary
        Application a4 = saveApp(s4, drive1, ApplicationStatus.SHORTLISTED); // eligible, unmarked on drive1
        Application a5 = saveApp(s1, drive2, ApplicationStatus.APPLIED);     // unmarked drive for s1
        Application a6 = saveApp(s1, drive3, ApplicationStatus.WITHDRAWN);   // withdrawn drive for s1 (even with historical row)

        LocalDateTime now = LocalDateTime.of(2026, 12, 21, 10, 0);

        Attendance att1 = new Attendance();
        att1.setApplication(a1);
        att1.setAttendanceStatus(AttendanceStatus.PRESENT);
        att1.setMarkedBy(admin);
        att1.setCreatedAt(now);
        att1.setUpdatedAt(now);
        attendanceRepository.saveAndFlush(att1);

        Attendance att2 = new Attendance();
        att2.setApplication(a2);
        att2.setAttendanceStatus(AttendanceStatus.ABSENT);
        att2.setMarkedBy(admin);
        att2.setCreatedAt(now.plusHours(1));
        att2.setUpdatedAt(now.plusHours(1));
        attendanceRepository.saveAndFlush(att2);

        Attendance att3 = new Attendance();
        att3.setApplication(a6);
        att3.setAttendanceStatus(AttendanceStatus.ABSENT);
        att3.setMarkedBy(admin);
        att3.setCreatedAt(now.plusHours(2));
        att3.setUpdatedAt(now.plusHours(2));
        attendanceRepository.saveAndFlush(att3);

        // Drive 1: 2 eligible applicants (a1 SELECTED, a4 SHORTLISTED); a2 REJECTED & a3 WITHDRAWN excluded
        // Eligible counts: totalApplicants=2, totalMarked=1, totalPresent=1, totalAbsent=0
        Tuple driveCounts = attendanceRepository.fetchDriveAttendanceCounts(
                drive1.getId(),
                AttendanceStatus.PRESENT,
                AttendanceStatus.ABSENT,
                ApplicationStatus.attendanceExcludedStatuses(),
                null
        );
        assertThat(driveCounts.get(0, Number.class).longValue()).isEqualTo(2L);
        assertThat(driveCounts.get(1, Number.class).longValue()).isEqualTo(1L);
        assertThat(driveCounts.get(2, Number.class).longValue()).isEqualTo(1L);
        assertThat(driveCounts.get(3, Number.class).longValue()).isEqualTo(0L);

        // Student s1: 2 eligible applied (a1 SELECTED, a5 APPLIED); a6 WITHDRAWN excluded -> totalApplied=2, marked=1 PRESENT
        Tuple s1Counts = attendanceRepository.fetchStudentAttendanceCounts(
                s1.getId(),
                AttendanceStatus.PRESENT,
                AttendanceStatus.ABSENT,
                ApplicationStatus.attendanceExcludedStatuses()
        );
        assertThat(s1Counts.get(0, Number.class).longValue()).isEqualTo(2L);
        assertThat(s1Counts.get(1, Number.class).longValue()).isEqualTo(1L);
        assertThat(s1Counts.get(2, Number.class).longValue()).isEqualTo(1L);
        assertThat(s1Counts.get(3, Number.class).longValue()).isEqualTo(0L);

        // Historical Attendance rows on REJECTED/WITHDRAWN applications remain intact
        assertThat(attendanceRepository.existsById(att2.getId())).isTrue();
        assertThat(attendanceRepository.existsById(att3.getId())).isTrue();

        // Filtered specification query
        Page<Attendance> filtered = attendanceRepository.findAll(
                AttendanceSpecifications.filterForAdmin(
                        drive1.getId(), null, null, AttendanceStatus.PRESENT, now.minusMinutes(1), now.plusMinutes(1)
                ),
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt"))
        );
        assertThat(filtered.getTotalElements()).isEqualTo(1L);
        assertThat(filtered.getContent().getFirst().getApplication().getStudent().getId()).isEqualTo(s1.getId());
    }

    private User saveUser(String name, String email, UserRole role) {
        User u = new User();
        u.setFullName(name);
        u.setEmail(email);
        u.setPassword("hashed");
        u.setRole(role);
        u.setEnabled(true);
        return userRepository.saveAndFlush(u);
    }

    private Student saveStudent(String email, String name, String enrollment) {
        User u = saveUser(name, email, UserRole.STUDENT);
        Student s = new Student();
        s.setUser(u);
        s.setCollegeName("JECRC");
        s.setCourse("B.Tech");
        s.setBranch("CSE");
        s.setEnrollmentNumber(enrollment);
        s.setCurrentSemester(7);
        s.setGraduationYear(2027);
        s.setCgpa(new BigDecimal("8.50"));
        s.setActiveBacklogs(0);
        s.setTotalBacklogs(0);
        s.setVerificationStatus(VerificationStatus.VERIFIED);
        s.setPlacementStatus(PlacementStatus.UNPLACED);
        return studentRepository.saveAndFlush(s);
    }

    private Company saveCompany(String email, String name) {
        User u = saveUser(name + " HR", email, UserRole.COMPANY);
        Company c = new Company();
        c.setUser(u);
        c.setCompanyName(name);
        c.setIndustry("Software");
        c.setLocation("Bengaluru");
        c.setCompanySize(CompanySize.MEDIUM_201_1000);
        c.setContactEmail(email);
        RecruiterInfo ri = new RecruiterInfo();
        ri.setName("Recruiter");
        ri.setEmail(email);
        c.setRecruiterInfo(ri);
        c.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        return companyRepository.saveAndFlush(c);
    }

    private PlacementDrive saveDrive(Company company, String title, DriveStatus status) {
        PlacementDrive d = new PlacementDrive();
        d.setCompany(company);
        d.setJobTitle(title);
        d.setJobDescription("Engineering role");
        d.setJobLocation("Bengaluru");
        d.setWorkMode(WorkMode.HYBRID);
        d.setEmploymentType(EmploymentType.FULL_TIME);
        d.setCtcLpa(new BigDecimal("18.00"));
        d.setMinCgpa(new BigDecimal("7.00"));
        d.setMaxActiveBacklogs(0);
        d.setVacancies(5);
        d.setApplicationOpeningDate(LocalDateTime.now().minusDays(5));
        d.setApplicationClosingDate(LocalDateTime.now().plusDays(5));
        d.setStatus(status);
        return driveRepository.saveAndFlush(d);
    }

    private Application saveApp(Student student, PlacementDrive drive, ApplicationStatus status) {
        Application a = new Application();
        a.setStudent(student);
        a.setDrive(drive);
        a.setStatus(status);
        return applicationRepository.saveAndFlush(a);
    }
}
