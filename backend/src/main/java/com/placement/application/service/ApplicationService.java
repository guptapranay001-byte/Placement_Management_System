package com.placement.application.service;

import com.placement.application.dto.ApplicationResponse;
import com.placement.application.dto.ApplicationSummaryResponse;
import com.placement.application.dto.ApplyDriveRequest;
import com.placement.application.dto.UpdateApplicationStatusRequest;
import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.application.repository.ApplicationSpecifications;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.common.response.PagedResponse;
import com.placement.common.util.SortValidationUtil;
import com.placement.company.entity.Company;
import com.placement.company.repository.CompanyRepository;
import com.placement.config.ApplicationProperties;
import com.placement.notification.event.PlacementNotificationEvent;
import com.placement.placement.dto.DriveEligibilityResponse;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.placement.service.DriveEligibilityCalculator;
import com.placement.resume.entity.Resume;
import com.placement.resume.repository.ResumeRepository;
import com.placement.security.AdminScope;
import com.placement.security.BranchAccessService;
import com.placement.student.entity.Student;
import com.placement.student.repository.StudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Set;

/**
 * Business logic for student placement drive applications, eligibility checks, resume association,
 * status progression, withdrawals, and strict company/student ownership enforcement.
 */
@Service
@RequiredArgsConstructor
public class ApplicationService {

    private static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of(
            "id",
            "status",
            "appliedAt",
            "updatedAt",
            "withdrawnAt"
    );

    private static final String ALLOWED_SORT_LIST = "id, status, appliedAt, updatedAt, withdrawnAt";

    private final ApplicationRepository applicationRepository;
    private final StudentRepository studentRepository;
    private final PlacementDriveRepository driveRepository;
    private final CompanyRepository companyRepository;
    private final ResumeRepository resumeRepository;
    private final DriveEligibilityCalculator eligibilityCalculator;
    private final ApplicationMapper applicationMapper;
    private final ApplicationProperties applicationProperties;
    private final ApplicationEventPublisher eventPublisher;
    private final BranchAccessService branchAccessService;
    private final Clock clock;

    @Transactional
    public ApplicationResponse applyToDrive(Long userId, ApplyDriveRequest request) {
        LocalDateTime now = LocalDateTime.now(clock);

        Student student = studentRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Student profile not found. Please complete your student profile before applying"
                ));

        // Lock the target drive after Student (Student -> PlacementDrive) so concurrent deleteDrive cannot bypass checks.
        driveRepository.lockById(request.getDriveId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Placement drive not found with id: " + request.getDriveId()
                ));

        PlacementDrive drive = driveRepository.findDetailedById(request.getDriveId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Placement drive not found with id: " + request.getDriveId()
                ));

        validateDriveAcceptingApplications(drive, now);

        if (applicationRepository.existsByStudentIdAndDriveId(student.getId(), drive.getId())) {
            throw new DuplicateResourceException("You have already applied to this placement drive");
        }

        DriveEligibilityResponse eligibility = eligibilityCalculator.evaluate(student, drive, now);
        if (!eligibility.isEligible()) {
            throw new BadRequestException(
                    "You are not eligible to apply for this placement drive: " + String.join("; ", eligibility.getReasons())
            );
        }

        Resume activeResume = resumeRepository.findByStudentIdAndActiveTrue(student.getId()).orElse(null);
        if (activeResume == null && applicationProperties.isRequireActiveResume()) {
            throw new BadRequestException("An active resume is required before applying to a placement drive");
        }

        Application application = new Application();
        application.setStudent(student);
        application.setDrive(drive);
        application.setResume(activeResume);
        application.setStatus(ApplicationStatus.APPLIED);

        try {
            Application saved = applicationRepository.saveAndFlush(application);
            eventPublisher.publishEvent(PlacementNotificationEvent.applicationSubmitted(saved));
            return applicationMapper.toResponse(saved, false);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException("You have already applied to this placement drive");
        }
    }

    @Transactional(readOnly = true)
    public PagedResponse<ApplicationSummaryResponse> listMyApplications(
            Long userId,
            ApplicationStatus status,
            Long driveId,
            Pageable pageable
    ) {
        validateSort(pageable);
        Student student = requireStudentByUserId(userId);
        Specification<Application> spec = ApplicationSpecifications.filterForStudent(student.getId(), status, driveId);
        Page<ApplicationSummaryResponse> page = applicationRepository.findSummaryPage(spec, pageable, false);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public ApplicationResponse getMyApplication(Long userId, Long applicationId) {
        Student student = requireStudentByUserId(userId);
        Application application = findDetailedApplicationById(applicationId);
        verifyStudentOwnership(student.getId(), application);
        return applicationMapper.toResponse(application, false);
    }

    @Transactional
    public ApplicationResponse withdrawMyApplication(Long userId, Long applicationId) {
        Student student = requireLockedStudentByUserId(userId);
        Long ownerStudentId = applicationRepository.findStudentIdById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Application not found with id: " + applicationId
                ));
        if (!ownerStudentId.equals(student.getId())) {
            throw new ForbiddenOperationException("You are not authorized to access another student's application");
        }
        Application application = lockAndLoadDetailedApplication(applicationId);
        verifyStudentOwnership(student.getId(), application);

        if (!application.getStatus().isWithdrawable()) {
            throw new BadRequestException(
                    "Cannot withdraw an application with current status: " + application.getStatus()
            );
        }

        application.setStatus(ApplicationStatus.WITHDRAWN);
        application.setWithdrawnAt(LocalDateTime.now(clock));
        Application saved = applicationRepository.saveAndFlush(application);
        eventPublisher.publishEvent(PlacementNotificationEvent.applicationWithdrawn(saved));
        return applicationMapper.toResponse(saved, false);
    }

    @Transactional(readOnly = true)
    public PagedResponse<ApplicationSummaryResponse> listApplicationsForAdmin(
            Long actingUserId,
            Long driveId,
            Long studentId,
            Long companyId,
            ApplicationStatus status,
            String branch,
            Integer graduationYear,
            LocalDateTime appliedFrom,
            LocalDateTime appliedTo,
            String search,
            Pageable pageable
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        String effectiveBranch = branchAccessService.resolveBranchFilter(scope, branch);
        validateSort(pageable);
        validateDateRange(appliedFrom, appliedTo);
        if (scope.isBranchAdmin()) {
            if (studentId != null) {
                studentRepository.findById(studentId).ifPresent(student ->
                        branchAccessService.assertCanAccessStudentBranch(scope, student.getBranch()));
            }
            if (driveId != null) {
                driveRepository.findDetailedById(driveId).ifPresent(drive ->
                        branchAccessService.assertCanAccessDriveBranches(scope, drive.getEligibleBranches()));
            }
        }
        Specification<Application> spec = ApplicationSpecifications.filterForAdmin(
                driveId, studentId, companyId, status, effectiveBranch, graduationYear, appliedFrom, appliedTo, search
        );
        Page<ApplicationSummaryResponse> page = applicationRepository.findSummaryPage(spec, pageable, true);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public ApplicationResponse getApplicationForAdmin(Long actingUserId, Long applicationId) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        Application application = findDetailedApplicationById(applicationId);
        branchAccessService.assertCanAccessStudentBranch(scope, application.getStudent().getBranch());
        return applicationMapper.toResponse(application, true);
    }

    @Transactional
    public ApplicationResponse updateApplicationStatusByAdmin(
            Long actingUserId,
            Long applicationId,
            UpdateApplicationStatusRequest request
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        Application application = lockStudentThenApplication(applicationId);
        branchAccessService.assertCanAccessStudentBranch(scope, application.getStudent().getBranch());
        return applyReviewerStatusUpdate(application, request);
    }

    @Transactional(readOnly = true)
    public PagedResponse<ApplicationSummaryResponse> listDriveApplicantsForAdmin(
            Long actingUserId,
            Long driveId,
            ApplicationStatus status,
            String branch,
            Integer graduationYear,
            LocalDateTime appliedFrom,
            LocalDateTime appliedTo,
            String search,
            Pageable pageable
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        String effectiveBranch = branchAccessService.resolveBranchFilter(scope, branch);
        validateSort(pageable);
        validateDateRange(appliedFrom, appliedTo);
        PlacementDrive drive = requireDriveById(driveId);
        if (scope.isBranchAdmin()) {
            branchAccessService.assertCanAccessDriveBranches(scope, drive.getEligibleBranches());
        }
        Specification<Application> spec = ApplicationSpecifications.filterForAdmin(
                driveId, null, null, status, effectiveBranch, graduationYear, appliedFrom, appliedTo, search
        );
        Page<ApplicationSummaryResponse> page = applicationRepository.findSummaryPage(spec, pageable, true);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public PagedResponse<ApplicationSummaryResponse> listApplicationsForCompany(
            Long userId,
            Long driveId,
            ApplicationStatus status,
            String branch,
            Integer graduationYear,
            LocalDateTime appliedFrom,
            LocalDateTime appliedTo,
            String search,
            Pageable pageable
    ) {
        validateSort(pageable);
        validateDateRange(appliedFrom, appliedTo);
        Company company = requireCompanyByUserId(userId);
        if (driveId != null) {
            verifyDriveOwnership(company.getId(), driveId);
        }
        Specification<Application> spec = ApplicationSpecifications.filterForCompany(
                company.getId(), driveId, status, branch, graduationYear, appliedFrom, appliedTo, search
        );
        Page<ApplicationSummaryResponse> page = applicationRepository.findSummaryPage(spec, pageable, true);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public PagedResponse<ApplicationSummaryResponse> listDriveApplicantsForCompany(
            Long userId,
            Long driveId,
            ApplicationStatus status,
            String branch,
            Integer graduationYear,
            LocalDateTime appliedFrom,
            LocalDateTime appliedTo,
            String search,
            Pageable pageable
    ) {
        validateSort(pageable);
        validateDateRange(appliedFrom, appliedTo);
        Company company = requireCompanyByUserId(userId);
        verifyDriveOwnership(company.getId(), driveId);

        Specification<Application> spec = ApplicationSpecifications.filterForCompany(
                company.getId(), driveId, status, branch, graduationYear, appliedFrom, appliedTo, search
        );
        Page<ApplicationSummaryResponse> page = applicationRepository.findSummaryPage(spec, pageable, true);
        return PagedResponse.from(page);
    }

    @Transactional
    public ApplicationResponse updateApplicationStatusByCompany(
            Long userId,
            Long applicationId,
            UpdateApplicationStatusRequest request
    ) {
        Company company = requireCompanyByUserId(userId);
        Application application = lockStudentThenApplication(applicationId);
        if (!application.getDrive().getCompany().getId().equals(company.getId())) {
            throw new ForbiddenOperationException(
                    "You are not authorized to access applications belonging to another company's placement drives"
            );
        }
        return applyReviewerStatusUpdate(application, request);
    }

    private ApplicationResponse applyReviewerStatusUpdate(
            Application application,
            UpdateApplicationStatusRequest request
    ) {
        ApplicationStatus currentStatus = application.getStatus();
        ApplicationStatus targetStatus = request.getStatus();

        if (targetStatus == ApplicationStatus.WITHDRAWN) {
            throw new BadRequestException("Applications can only be withdrawn by the applying student");
        }
        if (targetStatus == ApplicationStatus.CANCELLED) {
            throw new BadRequestException("Applications can only be cancelled when their placement drive is cancelled");
        }
        if (!currentStatus.canReviewerTransitionTo(targetStatus)) {
            throw new BadRequestException(
                    "Invalid status transition from " + currentStatus + " to " + targetStatus
                            + ". Allowed reviewer transitions: " + currentStatus.allowedReviewerTargets()
            );
        }

        if (targetStatus == ApplicationStatus.REJECTED) {
            if (request.getRejectionReason() == null || request.getRejectionReason().isBlank()) {
                throw new BadRequestException("Rejection reason is required when rejecting an application");
            }
            application.setRejectionReason(request.getRejectionReason().trim());
        } else if (request.getRejectionReason() != null && !request.getRejectionReason().isBlank()) {
            throw new BadRequestException("Rejection reason is only permitted when status is REJECTED");
        }

        if (request.getRemarks() != null) {
            String trimmedRemarks = request.getRemarks().trim();
            application.setRemarks(trimmedRemarks.isEmpty() ? null : trimmedRemarks);
        }

        application.setStatus(targetStatus);
        Application saved = applicationRepository.saveAndFlush(application);
        eventPublisher.publishEvent(PlacementNotificationEvent.applicationStatusChanged(saved, targetStatus));
        return applicationMapper.toResponse(saved, true);
    }

    private void validateDriveAcceptingApplications(PlacementDrive drive, LocalDateTime now) {
        if (drive.getStatus() != DriveStatus.OPEN) {
            throw new BadRequestException(
                    "Placement drive is not open for applications (status: " + drive.getStatus() + ")"
            );
        }
        if (now.isBefore(drive.getApplicationOpeningDate()) || now.isAfter(drive.getApplicationClosingDate())) {
            throw new BadRequestException(
                    "Applications are only accepted between "
                            + drive.getApplicationOpeningDate() + " and " + drive.getApplicationClosingDate()
            );
        }
    }

    private void validateDateRange(LocalDateTime appliedFrom, LocalDateTime appliedTo) {
        if (appliedFrom != null && appliedTo != null && appliedFrom.isAfter(appliedTo)) {
            throw new BadRequestException("appliedFrom must not be after appliedTo");
        }
    }

    private Student requireStudentByUserId(Long userId) {
        return studentRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Student profile not found for user id: " + userId
                ));
    }

    private Student requireLockedStudentByUserId(Long userId) {
        return studentRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Student profile not found for user id: " + userId
                ));
    }

    private Application lockStudentThenApplication(Long applicationId) {
        Long studentId = applicationRepository.findStudentIdById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Application not found with id: " + applicationId
                ));
        studentRepository.findByIdForUpdate(studentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Student not found with id: " + studentId
                ));
        return lockAndLoadDetailedApplication(applicationId);
    }

    private Application lockAndLoadDetailedApplication(Long applicationId) {
        applicationRepository.lockById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Application not found with id: " + applicationId
                ));
        return findDetailedApplicationById(applicationId);
    }

    private Company requireCompanyByUserId(Long userId) {
        return companyRepository.findDetailedByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Company profile not found for user id: " + userId
                ));
    }

    private PlacementDrive requireDriveById(Long driveId) {
        return driveRepository.findDetailedById(driveId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Placement drive not found with id: " + driveId
                ));
    }

    private Application findDetailedApplicationById(Long applicationId) {
        return applicationRepository.findDetailedById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Application not found with id: " + applicationId
                ));
    }

    private void verifyStudentOwnership(Long studentId, Application application) {
        if (!application.getStudent().getId().equals(studentId)) {
            throw new ForbiddenOperationException("You are not authorized to access another student's application");
        }
    }

    private void verifyDriveOwnership(Long companyId, Long driveId) {
        PlacementDrive drive = requireDriveById(driveId);
        if (!drive.getCompany().getId().equals(companyId)) {
            throw new ForbiddenOperationException(
                    "You are not authorized to access placement drives belonging to another company"
            );
        }
    }

    private void validateSort(Pageable pageable) {
        SortValidationUtil.validateSort(pageable, ALLOWED_SORT_PROPERTIES, ALLOWED_SORT_LIST);
    }
}
