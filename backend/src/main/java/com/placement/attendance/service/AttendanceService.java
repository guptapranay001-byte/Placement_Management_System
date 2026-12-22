package com.placement.attendance.service;

import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.attendance.dto.*;
import com.placement.attendance.dto.BulkAttendanceRequest.BulkAttendanceItem;
import com.placement.attendance.entity.Attendance;
import com.placement.attendance.entity.AttendanceStatus;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.attendance.repository.AttendanceSpecifications;
import com.placement.auth.entity.User;
import com.placement.auth.service.UserAccountLookupService;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.common.response.PagedResponse;
import com.placement.common.util.SortValidationUtil;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.security.AdminScope;
import com.placement.security.BranchAccessService;
import com.placement.student.entity.Student;
import com.placement.student.repository.StudentRepository;
import jakarta.persistence.Tuple;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Placement drive attendance workflows supporting individual/bulk marking, corrections,
 * deletions, drive rosters/summaries, and student attendance history/summaries.
 */
@Service
@RequiredArgsConstructor
public class AttendanceService {

    private static final BigDecimal ZERO_PERCENTAGE = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of(
            "id",
            "attendanceStatus",
            "createdAt",
            "updatedAt"
    );

    private static final String ALLOWED_SORT_LIST = "id, attendanceStatus, createdAt, updatedAt";

    private final AttendanceRepository attendanceRepository;
    private final ApplicationRepository applicationRepository;
    private final PlacementDriveRepository driveRepository;
    private final StudentRepository studentRepository;
    private final UserAccountLookupService userAccountLookupService;
    private final AttendanceMapper attendanceMapper;
    private final Clock clock;
    private final BranchAccessService branchAccessService;

    // --- Admin Operations ---

    @Transactional
    public AttendanceResponse markAttendance(Long adminUserId, MarkAttendanceRequest request) {
        AdminScope scope = branchAccessService.requireAdminScope(adminUserId);
        Application application = applicationRepository.findDetailedById(request.getApplicationId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Application not found with id: " + request.getApplicationId()
                ));

        branchAccessService.assertCanAccessStudentBranch(scope, application.getStudent().getBranch());
        validateApplicationEligibleForAttendance(application);

        if (attendanceRepository.existsByApplicationId(application.getId())) {
            throw new DuplicateResourceException(
                    "Attendance has already been recorded for application id: " + application.getId()
            );
        }

        User marker = userAccountLookupService.getRequiredUser(adminUserId);
        LocalDateTime now = now();

        Attendance attendance = new Attendance();
        attendance.setApplication(application);
        attendance.setAttendanceStatus(request.getStatus());
        attendance.setRemarks(normalizeRemarks(request.getRemarks()));
        attendance.setMarkedBy(marker);
        attendance.setCreatedAt(now);
        attendance.setUpdatedAt(now);

        try {
            Attendance saved = attendanceRepository.saveAndFlush(attendance);
            return attendanceMapper.toAdminResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException(
                    "Attendance has already been recorded for application id: " + application.getId()
            );
        }
    }

    @Transactional
    public BulkAttendanceResponse markBulkAttendance(Long adminUserId, BulkAttendanceRequest request) {
        AdminScope scope = branchAccessService.requireAdminScope(adminUserId);
        PlacementDrive drive = driveRepository.findDetailedById(request.getDriveId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Placement drive not found with id: " + request.getDriveId()
                ));

        if (scope.isBranchAdmin()) {
            branchAccessService.assertCanAccessDriveBranches(scope, drive.getEligibleBranches());
        }

        List<BulkAttendanceItem> items = request.getAttendanceRecords();
        Set<Long> seenIds = new LinkedHashSet<>();
        Set<Long> duplicateInRequest = new LinkedHashSet<>();
        for (BulkAttendanceItem item : items) {
            if (!seenIds.add(item.getApplicationId())) {
                duplicateInRequest.add(item.getApplicationId());
            }
        }
        if (!duplicateInRequest.isEmpty()) {
            throw new BadRequestException(
                    "Duplicate application IDs provided in bulk attendance request: " + duplicateInRequest
            );
        }

        Map<Long, Application> applicationsById = applicationRepository.findDetailedByIdIn(seenIds).stream()
                .collect(Collectors.toMap(Application::getId, Function.identity()));

        List<Long> missingAppIds = seenIds.stream()
                .filter(id -> !applicationsById.containsKey(id))
                .toList();
        if (!missingAppIds.isEmpty()) {
            throw new ResourceNotFoundException("Applications not found for ids: " + missingAppIds);
        }

        List<Long> wrongDriveAppIds = seenIds.stream()
                .filter(id -> !applicationsById.get(id).getDrive().getId().equals(drive.getId()))
                .toList();
        if (!wrongDriveAppIds.isEmpty()) {
            throw new BadRequestException(
                    "Applications do not belong to placement drive id " + drive.getId() + ": " + wrongDriveAppIds
            );
        }

        if (scope.isBranchAdmin()) {
            for (Long id : seenIds) {
                branchAccessService.assertCanAccessStudentBranch(scope, applicationsById.get(id).getStudent().getBranch());
            }
        }

        List<Long> ineligibleAppIds = seenIds.stream()
                .filter(id -> {
                    ApplicationStatus status = applicationsById.get(id).getStatus();
                    return status == null || !status.isAttendanceEligible();
                })
                .toList();
        if (!ineligibleAppIds.isEmpty()) {
            throw new BadRequestException(
                    "Attendance cannot be marked for WITHDRAWN, REJECTED, or CANCELLED applications: " + ineligibleAppIds
            );
        }

        List<Long> alreadyMarkedIds = attendanceRepository.findMarkedApplicationIds(seenIds);
        if (!alreadyMarkedIds.isEmpty()) {
            throw new DuplicateResourceException(
                    "Attendance is already recorded for application ids: " + alreadyMarkedIds
            );
        }

        User marker = userAccountLookupService.getRequiredUser(adminUserId);
        LocalDateTime now = now();
        List<Attendance> toSave = new ArrayList<>(items.size());

        for (BulkAttendanceItem item : items) {
            Attendance attendance = new Attendance();
            attendance.setApplication(applicationsById.get(item.getApplicationId()));
            attendance.setAttendanceStatus(item.getStatus());
            attendance.setRemarks(normalizeRemarks(item.getRemarks()));
            attendance.setMarkedBy(marker);
            attendance.setCreatedAt(now);
            attendance.setUpdatedAt(now);
            toSave.add(attendance);
        }

        try {
            List<Attendance> saved = attendanceRepository.saveAllAndFlush(toSave);
            List<AttendanceResponse> responses = saved.stream()
                    .map(attendanceMapper::toAdminResponse)
                    .toList();
            return BulkAttendanceResponse.builder()
                    .driveId(drive.getId())
                    .companyName(drive.getCompany().getCompanyName())
                    .jobTitle(drive.getJobTitle())
                    .totalMarked(responses.size())
                    .records(responses)
                    .build();
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException(
                    "One or more applications already have attendance recorded"
            );
        }
    }

    @Transactional(readOnly = true)
    public PagedResponse<AttendanceResponse> listAttendanceForAdmin(
            Long actingUserId,
            Long driveId,
            Long applicationId,
            Long studentId,
            AttendanceStatus status,
            LocalDateTime dateFrom,
            LocalDateTime dateTo,
            String branch,
            Pageable pageable
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        String effectiveBranch = branchAccessService.resolveBranchFilter(scope, branch);
        validateSort(pageable);
        if (dateFrom != null && dateTo != null && dateFrom.isAfter(dateTo)) {
            throw new BadRequestException("dateFrom cannot be after dateTo");
        }
        if (scope.isBranchAdmin()) {
            if (studentId != null) {
                studentRepository.findById(studentId).ifPresent(student ->
                        branchAccessService.assertCanAccessStudentBranch(scope, student.getBranch()));
            }
            if (applicationId != null) {
                applicationRepository.findDetailedById(applicationId).ifPresent(app ->
                        branchAccessService.assertCanAccessStudentBranch(scope, app.getStudent().getBranch()));
            }
            if (driveId != null) {
                driveRepository.findDetailedById(driveId).ifPresent(drive ->
                        branchAccessService.assertCanAccessDriveBranches(scope, drive.getEligibleBranches()));
            }
        }
        Specification<Attendance> spec = AttendanceSpecifications.filterForAdmin(
                driveId, applicationId, studentId, status, dateFrom, dateTo, effectiveBranch
        );
        Page<AttendanceResponse> page = attendanceRepository.findAdminSummaryPage(spec, pageable);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public AttendanceResponse getAttendanceForAdmin(Long actingUserId, Long attendanceId) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        Attendance attendance = loadDetailedAttendance(attendanceId);
        branchAccessService.assertCanAccessStudentBranch(scope, attendance.getApplication().getStudent().getBranch());
        return attendanceMapper.toAdminResponse(attendance);
    }

    @Transactional
    public AttendanceResponse updateAttendance(
            Long adminUserId,
            Long attendanceId,
            UpdateAttendanceRequest request
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(adminUserId);
        Attendance attendance = loadDetailedAttendance(attendanceId);
        branchAccessService.assertCanAccessStudentBranch(scope, attendance.getApplication().getStudent().getBranch());
        validateApplicationEligibleForAttendance(attendance.getApplication());
        User marker = userAccountLookupService.getRequiredUser(adminUserId);

        attendance.setAttendanceStatus(request.getStatus());
        attendance.setRemarks(normalizeRemarks(request.getRemarks()));
        attendance.setMarkedBy(marker);
        attendance.setUpdatedAt(now());

        Attendance saved = attendanceRepository.saveAndFlush(attendance);
        return attendanceMapper.toAdminResponse(saved);
    }

    @Transactional
    public void deleteAttendance(Long actingUserId, Long attendanceId) {
        branchAccessService.requireSuperAdmin(actingUserId);
        Attendance attendance = attendanceRepository.findById(attendanceId)
                .orElseThrow(() -> new ResourceNotFoundException("Attendance record not found with id: " + attendanceId));
        attendanceRepository.delete(attendance);
    }

    @Transactional(readOnly = true)
    public PagedResponse<AttendanceResponse> listDriveAttendance(
            Long actingUserId,
            Long driveId,
            AttendanceStatus status,
            String branch,
            Pageable pageable
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        String effectiveBranch = branchAccessService.resolveBranchFilter(scope, branch);
        validateSort(pageable);
        PlacementDrive drive = driveRepository.findDetailedById(driveId)
                .orElseThrow(() -> new ResourceNotFoundException("Placement drive not found with id: " + driveId));
        if (scope.isBranchAdmin()) {
            branchAccessService.assertCanAccessDriveBranches(scope, drive.getEligibleBranches());
        }
        Page<AttendanceResponse> page = attendanceRepository
                .findAdminSummaryPage(AttendanceSpecifications.forDrive(driveId, status, effectiveBranch), pageable);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public DriveAttendanceSummaryResponse getDriveAttendanceSummary(Long actingUserId, Long driveId, String branch) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        String effectiveBranch = branchAccessService.resolveBranchFilter(scope, branch);
        PlacementDrive drive = driveRepository.findDetailedById(driveId)
                .orElseThrow(() -> new ResourceNotFoundException("Placement drive not found with id: " + driveId));
        if (scope.isBranchAdmin()) {
            branchAccessService.assertCanAccessDriveBranches(scope, drive.getEligibleBranches());
        }

        Tuple counts = attendanceRepository.fetchDriveAttendanceCounts(
                driveId,
                AttendanceStatus.PRESENT,
                AttendanceStatus.ABSENT,
                ApplicationStatus.attendanceExcludedStatuses(),
                effectiveBranch
        );
        long totalApplicants = toLong(counts.get(0));
        long totalMarked = toLong(counts.get(1));
        long totalPresent = toLong(counts.get(2));
        long totalAbsent = toLong(counts.get(3));

        return DriveAttendanceSummaryResponse.builder()
                .driveId(drive.getId())
                .companyName(drive.getCompany().getCompanyName())
                .jobTitle(drive.getJobTitle())
                .totalApplicants(totalApplicants)
                .totalMarked(totalMarked)
                .totalPresent(totalPresent)
                .totalAbsent(totalAbsent)
                .unmarkedCount(Math.max(0L, totalApplicants - totalMarked))
                .attendanceCompletionPercentage(calculatePercentage(totalMarked, totalApplicants))
                .appearancePercentage(calculatePercentage(totalPresent, totalApplicants))
                .build();
    }

    // --- Student Operations ---

    @Transactional(readOnly = true)
    public PagedResponse<StudentAttendanceResponse> listMyAttendance(
            Long userId,
            Long driveId,
            AttendanceStatus status,
            Pageable pageable
    ) {
        validateSort(pageable);
        Student student = requireStudentByUserId(userId);
        Page<StudentAttendanceResponse> page = attendanceRepository
                .findStudentSummaryPage(AttendanceSpecifications.forStudent(student.getId(), driveId, status), pageable);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public StudentAttendanceSummaryResponse getMyAttendanceSummary(Long userId) {
        Student student = requireStudentByUserId(userId);
        Tuple counts = attendanceRepository.fetchStudentAttendanceCounts(
                student.getId(),
                AttendanceStatus.PRESENT,
                AttendanceStatus.ABSENT,
                ApplicationStatus.attendanceExcludedStatuses()
        );
        long totalApplied = toLong(counts.get(0));
        long totalMarked = toLong(counts.get(1));
        long totalPresent = toLong(counts.get(2));
        long totalAbsent = toLong(counts.get(3));

        return StudentAttendanceSummaryResponse.builder()
                .totalDrivesAppliedFor(totalApplied)
                .totalDrivesWithAttendanceMarked(totalMarked)
                .totalDrivesAppearedFor(totalPresent)
                .totalDrivesMarkedAbsent(totalAbsent)
                .pendingUnmarkedAttendanceCount(Math.max(0L, totalApplied - totalMarked))
                .overallAppearancePercentage(calculatePercentage(totalPresent, totalMarked))
                .build();
    }

    private Attendance loadDetailedAttendance(Long attendanceId) {
        return attendanceRepository.findDetailedById(attendanceId)
                .orElseThrow(() -> new ResourceNotFoundException("Attendance record not found with id: " + attendanceId));
    }

    private Student requireStudentByUserId(Long userId) {
        return studentRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Student profile not found for user id: " + userId
                ));
    }

    private String normalizeRemarks(String remarks) {
        return StringUtils.hasText(remarks) ? remarks.trim() : null;
    }

    private void validateApplicationEligibleForAttendance(Application application) {
        ApplicationStatus status = application.getStatus();
        if (status == null || !status.isAttendanceEligible()) {
            throw new BadRequestException(
                    "Attendance cannot be marked or updated for applications with status: " + status
            );
        }
    }

    private BigDecimal calculatePercentage(long numerator, long denominator) {
        if (numerator <= 0 || denominator <= 0) {
            return ZERO_PERCENTAGE;
        }
        return BigDecimal.valueOf(numerator)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
    }

    private long toLong(Object val) {
        return val instanceof Number number ? number.longValue() : 0L;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private void validateSort(Pageable pageable) {
        SortValidationUtil.validateSort(pageable, ALLOWED_SORT_PROPERTIES, ALLOWED_SORT_LIST);
    }
}
