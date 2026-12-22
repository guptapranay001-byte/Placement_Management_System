package com.placement.attendance.service;

import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.attendance.dto.*;
import com.placement.attendance.dto.BulkAttendanceRequest.BulkAttendanceItem;
import com.placement.attendance.entity.Attendance;
import com.placement.attendance.entity.AttendanceStatus;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.service.UserAccountLookupService;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.company.entity.Company;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.security.AdminScope;
import com.placement.security.AdminScopeResolver;
import com.placement.security.BranchAccessService;
import com.placement.student.entity.Student;
import com.placement.student.repository.StudentRepository;
import jakarta.persistence.Tuple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AttendanceServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-21T09:00:00Z"), ZoneOffset.UTC);

    @Mock
    private AttendanceRepository attendanceRepository;
    @Mock
    private ApplicationRepository applicationRepository;
    @Mock
    private PlacementDriveRepository driveRepository;
    @Mock
    private StudentRepository studentRepository;
    @Mock
    private UserAccountLookupService userAccountLookupService;
    @Mock
    private AdminScopeResolver adminScopeResolver;

    private AttendanceService attendanceService;

    private User adminUser;
    private PlacementDrive acmeDrive;
    private PlacementDrive otherDrive;
    private Application app1;
    private Application app2;

    @BeforeEach
    void setUp() {
        attendanceService = new AttendanceService(
                attendanceRepository,
                applicationRepository,
                driveRepository,
                studentRepository,
                userAccountLookupService,
                new AttendanceMapper(),
                FIXED_CLOCK,
                new BranchAccessService(adminScopeResolver)
        );
        lenient().when(adminScopeResolver.resolveForUser(1L))
                .thenReturn(new AdminScope(1L, UserRole.SUPER_ADMIN, null));

        adminUser = new User();
        adminUser.setId(1L);
        adminUser.setFullName("Placement Officer");
        adminUser.setEmail("admin@college.edu");
        adminUser.setRole(UserRole.SUPER_ADMIN);

        Company company = new Company();
        company.setId(5L);
        company.setCompanyName("ABC Technologies");

        acmeDrive = new PlacementDrive();
        acmeDrive.setId(10L);
        acmeDrive.setCompany(company);
        acmeDrive.setJobTitle("Backend Engineer");
        acmeDrive.setStatus(DriveStatus.COMPLETED);

        otherDrive = new PlacementDrive();
        otherDrive.setId(20L);
        otherDrive.setCompany(company);
        otherDrive.setJobTitle("Data Analyst");
        otherDrive.setStatus(DriveStatus.OPEN);

        app1 = buildApplication(101L, 100L, "Ishita Verma", "23BCON101", acmeDrive);
        app2 = buildApplication(102L, 200L, "Rohan Kapoor", "23BCON102", acmeDrive);
    }

    @Test
    void markAttendance_succeedsEvenOnCompletedDriveWithoutMutatingApplicationStatus() {
        MarkAttendanceRequest req = new MarkAttendanceRequest();
        req.setApplicationId(101L);
        req.setStatus(AttendanceStatus.PRESENT);
        req.setRemarks("  Appeared on campus  ");

        when(applicationRepository.findDetailedById(101L)).thenReturn(Optional.of(app1));
        when(attendanceRepository.existsByApplicationId(101L)).thenReturn(false);
        when(userAccountLookupService.getRequiredUser(1L)).thenReturn(adminUser);
        when(attendanceRepository.saveAndFlush(any(Attendance.class))).thenAnswer(inv -> {
            Attendance a = inv.getArgument(0);
            a.setId(500L);
            return a;
        });

        AttendanceResponse res = attendanceService.markAttendance(1L, req);

        assertThat(res.getId()).isEqualTo(500L);
        assertThat(res.getStatus()).isEqualTo(AttendanceStatus.PRESENT);
        assertThat(res.getRemarks()).isEqualTo("Appeared on campus");
        assertThat(res.getMarkedByUserId()).isEqualTo(1L);
        assertThat(app1.getStatus()).isEqualTo(ApplicationStatus.APPLIED);
    }

    @Test
    void markAttendance_rejectsDuplicateAndMissingApplication() {
        MarkAttendanceRequest req = new MarkAttendanceRequest();
        req.setApplicationId(101L);
        req.setStatus(AttendanceStatus.ABSENT);

        when(applicationRepository.findDetailedById(101L)).thenReturn(Optional.of(app1));
        when(attendanceRepository.existsByApplicationId(101L)).thenReturn(true);

        assertThatThrownBy(() -> attendanceService.markAttendance(1L, req))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("101");
        verify(attendanceRepository, never()).saveAndFlush(any());

        when(applicationRepository.findDetailedById(999L)).thenReturn(Optional.empty());
        req.setApplicationId(999L);
        assertThatThrownBy(() -> attendanceService.markAttendance(1L, req))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void markBulkAttendance_succeedsAtomicallyAndRejectsWrongDriveDuplicatesAndAlreadyMarked() {
        BulkAttendanceItem i1 = new BulkAttendanceItem();
        i1.setApplicationId(101L);
        i1.setStatus(AttendanceStatus.PRESENT);

        BulkAttendanceItem i2 = new BulkAttendanceItem();
        i2.setApplicationId(102L);
        i2.setStatus(AttendanceStatus.ABSENT);

        BulkAttendanceRequest validBulk = new BulkAttendanceRequest();
        validBulk.setDriveId(10L);
        validBulk.setAttendanceRecords(List.of(i1, i2));

        when(driveRepository.findDetailedById(10L)).thenReturn(Optional.of(acmeDrive));
        when(applicationRepository.findDetailedByIdIn(Set.of(101L, 102L))).thenReturn(List.of(app1, app2));
        when(attendanceRepository.findMarkedApplicationIds(Set.of(101L, 102L))).thenReturn(List.of());
        when(userAccountLookupService.getRequiredUser(1L)).thenReturn(adminUser);
        when(attendanceRepository.saveAllAndFlush(anyList())).thenAnswer(inv -> {
            List<Attendance> list = inv.getArgument(0);
            list.get(0).setId(1L);
            list.get(1).setId(2L);
            return list;
        });

        BulkAttendanceResponse bulkRes = attendanceService.markBulkAttendance(1L, validBulk);
        assertThat(bulkRes.getTotalMarked()).isEqualTo(2);
        assertThat(bulkRes.getRecords()).extracting(AttendanceResponse::getStatus)
                .containsExactly(AttendanceStatus.PRESENT, AttendanceStatus.ABSENT);

        // Wrong drive application rejected before save
        Application wrongDriveApp = buildApplication(103L, 300L, "Other", "23BCON103", otherDrive);
        BulkAttendanceItem wrongItem = new BulkAttendanceItem();
        wrongItem.setApplicationId(103L);
        wrongItem.setStatus(AttendanceStatus.PRESENT);

        BulkAttendanceRequest wrongDriveReq = new BulkAttendanceRequest();
        wrongDriveReq.setDriveId(10L);
        wrongDriveReq.setAttendanceRecords(List.of(i1, wrongItem));

        when(applicationRepository.findDetailedByIdIn(anyCollection())).thenReturn(List.of(app1, wrongDriveApp));
        assertThatThrownBy(() -> attendanceService.markBulkAttendance(1L, wrongDriveReq))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("103");
        verify(attendanceRepository, times(1)).saveAllAndFlush(anyList());

        // Duplicate application ID within request rejected
        BulkAttendanceRequest duplicatePayloadReq = new BulkAttendanceRequest();
        duplicatePayloadReq.setDriveId(10L);
        duplicatePayloadReq.setAttendanceRecords(List.of(i1, i1));
        assertThatThrownBy(() -> attendanceService.markBulkAttendance(1L, duplicatePayloadReq))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Duplicate");

        // Already marked application rejected without overwriting
        when(applicationRepository.findDetailedByIdIn(Set.of(101L, 102L))).thenReturn(List.of(app1, app2));
        when(attendanceRepository.findMarkedApplicationIds(Set.of(101L, 102L))).thenReturn(List.of(101L));
        assertThatThrownBy(() -> attendanceService.markBulkAttendance(1L, validBulk))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("101");
    }

    @Test
    void updateAndDeleteAttendance_modifyOrRemoveSafely() {
        Attendance existing = new Attendance();
        existing.setId(77L);
        existing.setApplication(app1);
        existing.setAttendanceStatus(AttendanceStatus.ABSENT);
        existing.setMarkedBy(adminUser);
        existing.setCreatedAt(LocalDateTime.now(FIXED_CLOCK).minusHours(2));
        existing.setUpdatedAt(LocalDateTime.now(FIXED_CLOCK).minusHours(2));

        when(attendanceRepository.findDetailedById(77L)).thenReturn(Optional.of(existing));
        when(userAccountLookupService.getRequiredUser(1L)).thenReturn(adminUser);
        when(attendanceRepository.saveAndFlush(any(Attendance.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateAttendanceRequest updateReq = new UpdateAttendanceRequest();
        updateReq.setStatus(AttendanceStatus.PRESENT);
        updateReq.setRemarks("Verified biometric sheet");

        AttendanceResponse updated = attendanceService.updateAttendance(1L, 77L, updateReq);
        assertThat(updated.getStatus()).isEqualTo(AttendanceStatus.PRESENT);
        assertThat(updated.getRemarks()).isEqualTo("Verified biometric sheet");

        when(attendanceRepository.findById(77L)).thenReturn(Optional.of(existing));
        attendanceService.deleteAttendance(1L, 77L);
        verify(attendanceRepository).delete(existing);
    }

    @Test
    void markAndUpdateAttendance_rejectsWithdrawnAndRejectedAndAllowsAllFourEligibleStatuses() {
        for (ApplicationStatus ineligible : List.of(ApplicationStatus.WITHDRAWN, ApplicationStatus.REJECTED)) {
            app1.setStatus(ineligible);

            MarkAttendanceRequest markReq = new MarkAttendanceRequest();
            markReq.setApplicationId(101L);
            markReq.setStatus(AttendanceStatus.PRESENT);
            when(applicationRepository.findDetailedById(101L)).thenReturn(Optional.of(app1));

            assertThatThrownBy(() -> attendanceService.markAttendance(1L, markReq))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining(ineligible.name());

            Attendance existing = new Attendance();
            existing.setId(88L);
            existing.setApplication(app1);
            existing.setAttendanceStatus(AttendanceStatus.PRESENT);
            existing.setMarkedBy(adminUser);
            UpdateAttendanceRequest updateReq = new UpdateAttendanceRequest();
            updateReq.setStatus(AttendanceStatus.ABSENT);
            when(attendanceRepository.findDetailedById(88L)).thenReturn(Optional.of(existing));

            assertThatThrownBy(() -> attendanceService.updateAttendance(1L, 88L, updateReq))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining(ineligible.name());

            BulkAttendanceItem i1 = new BulkAttendanceItem();
            i1.setApplicationId(101L);
            i1.setStatus(AttendanceStatus.PRESENT);
            BulkAttendanceItem i2 = new BulkAttendanceItem();
            i2.setApplicationId(102L);
            i2.setStatus(AttendanceStatus.ABSENT);
            app2.setStatus(ApplicationStatus.APPLIED);

            BulkAttendanceRequest bulkReq = new BulkAttendanceRequest();
            bulkReq.setDriveId(10L);
            bulkReq.setAttendanceRecords(List.of(i1, i2));

            when(driveRepository.findDetailedById(10L)).thenReturn(Optional.of(acmeDrive));
            when(applicationRepository.findDetailedByIdIn(Set.of(101L, 102L))).thenReturn(List.of(app1, app2));

            assertThatThrownBy(() -> attendanceService.markBulkAttendance(1L, bulkReq))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("101");
        }

        verify(attendanceRepository, never()).saveAndFlush(any());
        verify(attendanceRepository, never()).saveAllAndFlush(anyList());

        when(attendanceRepository.existsByApplicationId(101L)).thenReturn(false);
        when(userAccountLookupService.getRequiredUser(1L)).thenReturn(adminUser);
        when(attendanceRepository.saveAndFlush(any(Attendance.class))).thenAnswer(inv -> {
            Attendance a = inv.getArgument(0);
            a.setId(600L);
            return a;
        });

        for (ApplicationStatus eligible : List.of(
                ApplicationStatus.APPLIED,
                ApplicationStatus.UNDER_REVIEW,
                ApplicationStatus.SHORTLISTED,
                ApplicationStatus.SELECTED
        )) {
            app1.setStatus(eligible);
            MarkAttendanceRequest markReq = new MarkAttendanceRequest();
            markReq.setApplicationId(101L);
            markReq.setStatus(AttendanceStatus.PRESENT);
            when(applicationRepository.findDetailedById(101L)).thenReturn(Optional.of(app1));

            AttendanceResponse res = attendanceService.markAttendance(1L, markReq);
            assertThat(res.getApplicationStatus()).isEqualTo(eligible);
        }
    }

    @Test
    void summaries_calculatePercentagesSafelyIncludingZeroRecordAndUnmarkedCases() {
        // Drive summary: 4 applicants, 2 marked (1 PRESENT, 1 ABSENT, 2 unmarked NOT counted as absent)
        Tuple driveCounts = mockTuple(4L, 2L, 1L, 1L);
        when(driveRepository.findDetailedById(10L)).thenReturn(Optional.of(acmeDrive));
        when(attendanceRepository.fetchDriveAttendanceCounts(
                10L, AttendanceStatus.PRESENT, AttendanceStatus.ABSENT, ApplicationStatus.attendanceExcludedStatuses(), null
        )).thenReturn(driveCounts);

        DriveAttendanceSummaryResponse driveSummary = attendanceService.getDriveAttendanceSummary(1L, 10L, null);
        assertThat(driveSummary.getTotalApplicants()).isEqualTo(4L);
        assertThat(driveSummary.getTotalMarked()).isEqualTo(2L);
        assertThat(driveSummary.getTotalPresent()).isEqualTo(1L);
        assertThat(driveSummary.getTotalAbsent()).isEqualTo(1L);
        assertThat(driveSummary.getUnmarkedCount()).isEqualTo(2L);
        assertThat(driveSummary.getAttendanceCompletionPercentage()).isEqualByComparingTo("50.00");
        assertThat(driveSummary.getAppearancePercentage()).isEqualByComparingTo("25.00");

        // Zero-applicant drive summary
        Tuple emptyCounts = mockTuple(0L, 0L, 0L, 0L);
        when(attendanceRepository.fetchDriveAttendanceCounts(
                10L, AttendanceStatus.PRESENT, AttendanceStatus.ABSENT, ApplicationStatus.attendanceExcludedStatuses(), null
        )).thenReturn(emptyCounts);
        DriveAttendanceSummaryResponse emptyDrive = attendanceService.getDriveAttendanceSummary(1L, 10L, null);
        assertThat(emptyDrive.getAttendanceCompletionPercentage()).isEqualByComparingTo("0.00");
        assertThat(emptyDrive.getAppearancePercentage()).isEqualByComparingTo("0.00");

        // Student summary: 5 applied, 3 marked (2 PRESENT, 1 ABSENT -> 66.67%)
        Student student = app1.getStudent();
        when(studentRepository.findByUserId(1000L)).thenReturn(Optional.of(student));
        Tuple studentCounts = mockTuple(5L, 3L, 2L, 1L);
        when(attendanceRepository.fetchStudentAttendanceCounts(
                100L, AttendanceStatus.PRESENT, AttendanceStatus.ABSENT, ApplicationStatus.attendanceExcludedStatuses()
        )).thenReturn(studentCounts);

        StudentAttendanceSummaryResponse studentSummary = attendanceService.getMyAttendanceSummary(1000L);
        assertThat(studentSummary.getTotalDrivesAppliedFor()).isEqualTo(5L);
        assertThat(studentSummary.getTotalDrivesWithAttendanceMarked()).isEqualTo(3L);
        assertThat(studentSummary.getTotalDrivesAppearedFor()).isEqualTo(2L);
        assertThat(studentSummary.getTotalDrivesMarkedAbsent()).isEqualTo(1L);
        assertThat(studentSummary.getPendingUnmarkedAttendanceCount()).isEqualTo(2L);
        assertThat(studentSummary.getOverallAppearancePercentage()).isEqualByComparingTo("66.67");

        // Student with 0 marked drives -> 0.00%
        Tuple zeroMarkedCounts = mockTuple(2L, 0L, 0L, 0L);
        when(attendanceRepository.fetchStudentAttendanceCounts(
                100L, AttendanceStatus.PRESENT, AttendanceStatus.ABSENT, ApplicationStatus.attendanceExcludedStatuses()
        )).thenReturn(zeroMarkedCounts);
        assertThat(attendanceService.getMyAttendanceSummary(1000L).getOverallAppearancePercentage())
                .isEqualByComparingTo("0.00");
    }

    private Tuple mockTuple(long a, long b, long c, long d) {
        Tuple tuple = mock(Tuple.class);
        when(tuple.get(0)).thenReturn(a);
        when(tuple.get(1)).thenReturn(b);
        when(tuple.get(2)).thenReturn(c);
        when(tuple.get(3)).thenReturn(d);
        return tuple;
    }

    private Application buildApplication(
            Long appId,
            Long studentId,
            String studentName,
            String enrollment,
            PlacementDrive drive
    ) {
        User u = new User();
        u.setId(studentId + 10);
        u.setFullName(studentName);
        u.setEmail(enrollment.toLowerCase() + "@college.edu");
        u.setRole(UserRole.STUDENT);

        Student s = new Student();
        s.setId(studentId);
        s.setUser(u);
        s.setEnrollmentNumber(enrollment);
        s.setBranch("CSE");
        s.setGraduationYear(2027);

        Application a = new Application();
        a.setId(appId);
        a.setStudent(s);
        a.setDrive(drive);
        a.setStatus(ApplicationStatus.APPLIED);
        return a;
    }
}
