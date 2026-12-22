package com.placement.interview.service;

import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.common.response.PagedResponse;
import com.placement.common.util.EmailNormalizer;
import com.placement.common.util.SortValidationUtil;
import com.placement.company.entity.Company;
import com.placement.company.repository.CompanyRepository;
import com.placement.config.InterviewProperties;
import com.placement.interview.dto.*;
import com.placement.interview.entity.Interview;
import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewStatus;
import com.placement.interview.entity.InterviewType;
import com.placement.interview.repository.InterviewRepository;
import com.placement.interview.repository.InterviewSpecifications;
import com.placement.notification.event.PlacementNotificationEvent;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.security.AdminScope;
import com.placement.security.BranchAccessService;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Business logic for scheduling, rescheduling, moderating, evaluating, and querying placement interviews.
 */
@Service
@RequiredArgsConstructor
public class InterviewService {

    private static final Set<ApplicationStatus> INTERVIEW_ELIGIBLE_APPLICATION_STATUSES = Set.of(
            ApplicationStatus.APPLIED,
            ApplicationStatus.UNDER_REVIEW,
            ApplicationStatus.SHORTLISTED
    );

    private static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of(
            "id",
            "roundName",
            "roundNumber",
            "interviewType",
            "interviewMode",
            "scheduledAt",
            "durationMinutes",
            "status",
            "createdAt",
            "updatedAt"
    );

    private static final String ALLOWED_SORT_LIST =
            "id, roundName, roundNumber, interviewType, interviewMode, scheduledAt, durationMinutes, status, createdAt, updatedAt";

    private static final List<InterviewStatus> ROUND_BLOCKING_STATUSES = List.of(
            InterviewStatus.SCHEDULED,
            InterviewStatus.RESCHEDULED,
            InterviewStatus.COMPLETED
    );

    private static final List<InterviewStatus> SCHEDULE_CONFLICT_STATUSES = List.of(
            InterviewStatus.SCHEDULED,
            InterviewStatus.RESCHEDULED
    );

    private final InterviewRepository interviewRepository;
    private final ApplicationRepository applicationRepository;
    private final CompanyRepository companyRepository;
    private final StudentRepository studentRepository;
    private final PlacementDriveRepository driveRepository;
    private final InterviewProperties interviewProperties;
    private final InterviewMapper interviewMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final BranchAccessService branchAccessService;
    private final Clock clock;

    // --- Admin Operations ---

    @Transactional
    public InterviewResponse scheduleInterviewByAdmin(Long actingUserId, ScheduleInterviewRequest request) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        Application application = lockStudentAndLoadApplication(request.getApplicationId());
        branchAccessService.assertCanAccessStudentBranch(scope, application.getStudent().getBranch());
        return createInterviewCore(application, request);
    }

    @Transactional(readOnly = true)
    public PagedResponse<InterviewSummaryResponse> listInterviewsForAdmin(
            Long actingUserId,
            Long applicationId,
            Long studentId,
            Long driveId,
            Long companyId,
            InterviewStatus status,
            InterviewType interviewType,
            InterviewMode interviewMode,
            LocalDateTime scheduledFrom,
            LocalDateTime scheduledTo,
            String search,
            String branch,
            Pageable pageable
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        String effectiveBranch = branchAccessService.resolveBranchFilter(scope, branch);
        validateSort(pageable);
        validateDateRange(scheduledFrom, scheduledTo);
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
        Specification<Interview> spec = InterviewSpecifications.filterForAdmin(
                applicationId, studentId, driveId, companyId, status, interviewType, interviewMode,
                scheduledFrom, scheduledTo, search, effectiveBranch
        );
        Page<InterviewSummaryResponse> page = interviewRepository.findSummaryPage(spec, pageable, true);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public InterviewResponse getInterviewForAdmin(Long actingUserId, Long interviewId) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        Interview interview = findDetailedInterviewById(interviewId);
        branchAccessService.assertCanAccessStudentBranch(scope, interview.getApplication().getStudent().getBranch());
        return interviewMapper.toResponse(interview, true);
    }

    @Transactional
    public InterviewResponse updateInterviewByAdmin(
            Long actingUserId,
            Long interviewId,
            UpdateInterviewRequest request
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        Interview interview = lockStudentThenInterview(interviewId);
        branchAccessService.assertCanAccessStudentBranch(scope, interview.getApplication().getStudent().getBranch());
        return updateInterviewCore(interview, request);
    }

    @Transactional
    public InterviewResponse updateInterviewStatusByAdmin(
            Long actingUserId,
            Long interviewId,
            UpdateInterviewStatusRequest request
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        Interview interview = lockStudentThenInterview(interviewId);
        branchAccessService.assertCanAccessStudentBranch(scope, interview.getApplication().getStudent().getBranch());
        return updateStatusCore(interview, request);
    }

    @Transactional
    public InterviewResponse submitFeedbackByAdmin(
            Long actorUserId,
            Long interviewId,
            InterviewFeedbackRequest request
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(actorUserId);
        Interview interview = lockStudentThenInterview(interviewId);
        branchAccessService.assertCanAccessStudentBranch(scope, interview.getApplication().getStudent().getBranch());
        return submitFeedbackCore(interview, request, actorUserId);
    }

    @Transactional
    public void deleteInterviewByAdmin(Long actingUserId, Long interviewId) {
        branchAccessService.requireSuperAdmin(actingUserId);
        Interview interview = lockStudentThenInterview(interviewId);
        interviewRepository.delete(interview);
    }

    // --- Company Operations ---

    @Transactional
    public InterviewResponse scheduleInterviewByCompany(Long companyUserId, ScheduleInterviewRequest request) {
        Company company = requireCompanyByUserId(companyUserId);
        Application application = lockStudentAndLoadApplication(request.getApplicationId());
        verifyCompanyOwnsApplication(company.getId(), application);
        return createInterviewCore(application, request);
    }

    @Transactional(readOnly = true)
    public PagedResponse<InterviewSummaryResponse> listInterviewsForCompany(
            Long companyUserId,
            Long applicationId,
            Long driveId,
            InterviewStatus status,
            InterviewType interviewType,
            InterviewMode interviewMode,
            LocalDateTime scheduledFrom,
            LocalDateTime scheduledTo,
            String search,
            Pageable pageable
    ) {
        validateSort(pageable);
        validateDateRange(scheduledFrom, scheduledTo);
        Company company = requireCompanyByUserId(companyUserId);
        if (driveId != null) {
            verifyCompanyOwnsDrive(company.getId(), driveId);
        }
        if (applicationId != null) {
            Application application = findDetailedApplicationById(applicationId);
            verifyCompanyOwnsApplication(company.getId(), application);
        }

        Specification<Interview> spec = InterviewSpecifications.filterForCompany(
                company.getId(), applicationId, driveId, status, interviewType, interviewMode,
                scheduledFrom, scheduledTo, search
        );
        Page<InterviewSummaryResponse> page = interviewRepository.findSummaryPage(spec, pageable, true);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public InterviewResponse getInterviewForCompany(Long companyUserId, Long interviewId) {
        Company company = requireCompanyByUserId(companyUserId);
        Interview interview = findDetailedInterviewById(interviewId);
        verifyCompanyOwnsApplication(company.getId(), interview.getApplication());
        return interviewMapper.toResponse(interview, true);
    }

    @Transactional
    public InterviewResponse updateInterviewByCompany(
            Long companyUserId,
            Long interviewId,
            UpdateInterviewRequest request
    ) {
        Company company = requireCompanyByUserId(companyUserId);
        Interview interview = lockStudentThenInterview(interviewId);
        verifyCompanyOwnsApplication(company.getId(), interview.getApplication());
        return updateInterviewCore(interview, request);
    }

    @Transactional
    public InterviewResponse updateInterviewStatusByCompany(
            Long companyUserId,
            Long interviewId,
            UpdateInterviewStatusRequest request
    ) {
        Company company = requireCompanyByUserId(companyUserId);
        Interview interview = lockStudentThenInterview(interviewId);
        verifyCompanyOwnsApplication(company.getId(), interview.getApplication());
        return updateStatusCore(interview, request);
    }

    @Transactional
    public InterviewResponse submitFeedbackByCompany(
            Long companyUserId,
            Long interviewId,
            InterviewFeedbackRequest request
    ) {
        Company company = requireCompanyByUserId(companyUserId);
        Interview interview = lockStudentThenInterview(interviewId);
        verifyCompanyOwnsApplication(company.getId(), interview.getApplication());
        return submitFeedbackCore(interview, request, companyUserId);
    }

    // --- Student Operations ---

    @Transactional(readOnly = true)
    public PagedResponse<InterviewSummaryResponse> listMyInterviews(
            Long studentUserId,
            InterviewStatus status,
            InterviewType interviewType,
            InterviewMode interviewMode,
            Pageable pageable
    ) {
        validateSort(pageable);
        Student student = requireStudentByUserId(studentUserId);
        Specification<Interview> spec = InterviewSpecifications.filterForStudent(
                student.getId(), status, interviewType, interviewMode
        );
        Page<InterviewSummaryResponse> page = interviewRepository.findSummaryPage(spec, pageable, false);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public InterviewResponse getMyInterview(Long studentUserId, Long interviewId) {
        Student student = requireStudentByUserId(studentUserId);
        Interview interview = findDetailedInterviewById(interviewId);
        if (!interview.getApplication().getStudent().getId().equals(student.getId())) {
            throw new ForbiddenOperationException("You are not authorized to access another student's interview");
        }
        return interviewMapper.toResponse(interview, false);
    }

    // --- Shared Core Workflows ---

    private InterviewResponse createInterviewCore(Application application, ScheduleInterviewRequest request) {
        validateApplicationEligibleForInterview(application);
        ValidatedSchedule validated = validateAndNormalizeSchedule(request, LocalDateTime.now(clock));

        validateNoDuplicateRound(application.getId(), request.getRoundNumber(), null);
        validateNoScheduleConflict(
                application.getStudent().getId(),
                request.getScheduledAt(),
                request.getDurationMinutes(),
                null
        );

        Interview interview = new Interview();
        interview.setApplication(application);
        interview.setStatus(InterviewStatus.SCHEDULED);
        interviewMapper.applyScheduleFields(
                interview,
                request,
                validated.interviewerEmail(),
                validated.meetingLink(),
                validated.interviewLocation()
        );

        Interview saved = interviewRepository.saveAndFlush(interview);
        eventPublisher.publishEvent(PlacementNotificationEvent.interviewScheduled(saved));
        return interviewMapper.toResponse(saved, true);
    }

    private InterviewResponse updateInterviewCore(Interview interview, UpdateInterviewRequest request) {
        if (!interview.getStatus().isScheduleEditable()) {
            throw new BadRequestException(
                    "Cannot update or reschedule an interview with status: " + interview.getStatus()
            );
        }

        Application application = interview.getApplication();
        validateApplicationEligibleForInterview(application);
        ValidatedSchedule validated = validateAndNormalizeSchedule(request, LocalDateTime.now(clock));

        validateNoDuplicateRound(application.getId(), request.getRoundNumber(), interview.getId());
        validateNoScheduleConflict(
                application.getStudent().getId(),
                request.getScheduledAt(),
                request.getDurationMinutes(),
                interview.getId()
        );

        boolean scheduleChanged = !Objects.equals(interview.getScheduledAt(), request.getScheduledAt())
                || !Objects.equals(interview.getDurationMinutes(), request.getDurationMinutes())
                || !Objects.equals(interview.getInterviewMode(), request.getInterviewMode())
                || !Objects.equals(interview.getMeetingLink(), validated.meetingLink())
                || !Objects.equals(interview.getInterviewLocation(), validated.interviewLocation())
                || !Objects.equals(interview.getRoundNumber(), request.getRoundNumber());

        if (!Objects.equals(interview.getScheduledAt(), request.getScheduledAt())) {
            interview.setStatus(InterviewStatus.RESCHEDULED);
        }

        interviewMapper.applyScheduleFields(
                interview,
                request,
                validated.interviewerEmail(),
                validated.meetingLink(),
                validated.interviewLocation()
        );

        Interview saved = interviewRepository.saveAndFlush(interview);
        if (scheduleChanged || saved.getStatus() == InterviewStatus.RESCHEDULED) {
            eventPublisher.publishEvent(PlacementNotificationEvent.interviewRescheduled(saved));
        }
        return interviewMapper.toResponse(saved, true);
    }

    private InterviewResponse updateStatusCore(Interview interview, UpdateInterviewStatusRequest request) {
        InterviewStatus current = interview.getStatus();
        InterviewStatus target = request.getStatus();

        if (current == InterviewStatus.CANCELLED && target == InterviewStatus.COMPLETED) {
            throw new BadRequestException("Cancelled interviews must not be marked completed");
        }
        if (!current.canTransitionTo(target)) {
            throw new BadRequestException(
                    "Invalid interview status transition from " + current + " to " + target
                            + ". Allowed next statuses: " + current.allowedNextStatuses()
            );
        }

        if (request.getInternalRemarks() != null) {
            String trimmed = request.getInternalRemarks().trim();
            interview.setInternalRemarks(trimmed.isEmpty() ? null : trimmed);
        }

        interview.setStatus(target);
        Interview saved = interviewRepository.saveAndFlush(interview);
        switch (target) {
            case RESCHEDULED -> eventPublisher.publishEvent(PlacementNotificationEvent.interviewRescheduled(saved));
            case CANCELLED -> eventPublisher.publishEvent(PlacementNotificationEvent.interviewCancelled(saved));
            case COMPLETED -> eventPublisher.publishEvent(PlacementNotificationEvent.interviewCompleted(saved));
            case NO_SHOW -> eventPublisher.publishEvent(PlacementNotificationEvent.interviewNoShow(saved));
            default -> {
            }
        }
        return interviewMapper.toResponse(saved, true);
    }

    private InterviewResponse submitFeedbackCore(
            Interview interview,
            InterviewFeedbackRequest request,
            Long actorUserId
    ) {
        if (!interview.getStatus().canAcceptFeedback()) {
            throw new BadRequestException(
                    "Cannot submit interview feedback when interview status is: " + interview.getStatus()
            );
        }

        interviewMapper.applyFeedback(interview, request, actorUserId);
        Interview saved = interviewRepository.saveAndFlush(interview);
        eventPublisher.publishEvent(PlacementNotificationEvent.interviewOutcomeUpdated(saved));
        return interviewMapper.toResponse(saved, true);
    }

    private void validateApplicationEligibleForInterview(Application application) {
        if (!INTERVIEW_ELIGIBLE_APPLICATION_STATUSES.contains(application.getStatus())) {
            throw new BadRequestException(
                    "Cannot schedule or update an interview for an application with status: " + application.getStatus()
            );
        }
        PlacementDrive drive = application.getDrive();
        if (drive.getStatus() == DriveStatus.CANCELLED) {
            throw new BadRequestException("Cannot schedule an interview for a cancelled placement drive");
        }
        Student student = application.getStudent();
        if (student.getVerificationStatus() != VerificationStatus.VERIFIED) {
            throw new BadRequestException("Student profile must be VERIFIED before scheduling an interview");
        }
        if (student.getPlacementStatus() != PlacementStatus.UNPLACED) {
            throw new BadRequestException(
                    "Only UNPLACED applicants can be scheduled for interviews (current: " + student.getPlacementStatus() + ")"
            );
        }
    }

    private ValidatedSchedule validateAndNormalizeSchedule(UpdateInterviewRequest request, LocalDateTime now) {
        if (!request.getScheduledAt().isAfter(now)) {
            throw new BadRequestException("Scheduled interview date and time must be in the future");
        }

        int maxDuration = interviewProperties.getMaxDurationMinutes();
        Integer duration = request.getDurationMinutes();
        if (duration == null || duration <= 0 || duration > maxDuration) {
            throw new BadRequestException("Interview duration must be between 1 and " + maxDuration + " minutes");
        }

        String normalizedEmail = EmailNormalizer.normalize(request.getInterviewerEmail());
        if (normalizedEmail.isBlank()) {
            throw new BadRequestException("Interviewer email is required");
        }

        String sanitizedLink = null;
        String sanitizedLocation = null;

        if (request.getInterviewMode() == InterviewMode.ONLINE) {
            sanitizedLink = validateMeetingLink(request.getMeetingLink());
        } else if (request.getInterviewMode() == InterviewMode.OFFLINE) {
            String rawLoc = request.getInterviewLocation() == null ? "" : request.getInterviewLocation().trim();
            if (rawLoc.length() < 2) {
                throw new BadRequestException("OFFLINE interviews require a valid interview location");
            }
            sanitizedLocation = rawLoc;
        }

        return new ValidatedSchedule(normalizedEmail, sanitizedLink, sanitizedLocation);
    }

    private String validateMeetingLink(String rawLink) {
        if (rawLink == null || rawLink.isBlank()) {
            throw new BadRequestException("ONLINE interviews require a valid meeting link");
        }
        String trimmed = rawLink.trim();
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))
                    || host == null || host.isBlank()) {
                throw new BadRequestException("Meeting link must be a valid http:// or https:// URL");
            }
            return trimmed;
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Meeting link must be a valid http:// or https:// URL");
        }
    }

    private void validateNoDuplicateRound(Long applicationId, Integer roundNumber, Long excludeInterviewId) {
        if (interviewRepository.existsDuplicateRound(
                applicationId, roundNumber, ROUND_BLOCKING_STATUSES, excludeInterviewId
        )) {
            throw new DuplicateResourceException(
                    "An active or completed interview already exists for round " + roundNumber + " of this application"
            );
        }
    }

    private void validateNoScheduleConflict(
            Long studentId,
            LocalDateTime candidateStart,
            Integer durationMinutes,
            Long excludeInterviewId
    ) {
        LocalDateTime candidateEnd = candidateStart.plusMinutes(durationMinutes);
        List<Interview> activeInterviews = interviewRepository.findActiveInterviewsForStudent(
                studentId, SCHEDULE_CONFLICT_STATUSES, excludeInterviewId
        );

        for (Interview existing : activeInterviews) {
            LocalDateTime existingStart = existing.getScheduledAt();
            LocalDateTime existingEnd = existingStart.plusMinutes(existing.getDurationMinutes());
            if (existingStart.isBefore(candidateEnd) && candidateStart.isBefore(existingEnd)) {
                throw new DuplicateResourceException(
                        "Applicant already has a conflicting interview scheduled from "
                                + existingStart + " to " + existingEnd
                );
            }
        }
    }

    private void validateDateRange(LocalDateTime from, LocalDateTime to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequestException("scheduledFrom must not be after scheduledTo");
        }
    }

    private Application lockStudentAndLoadApplication(Long applicationId) {
        Long studentId = applicationRepository.findStudentIdById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found with id: " + applicationId));
        studentRepository.findByIdForUpdate(studentId)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found with id: " + studentId));
        return findDetailedApplicationById(applicationId);
    }

    private Interview lockStudentThenInterview(Long interviewId) {
        Long studentId = interviewRepository.findStudentIdByInterviewId(interviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Interview not found with id: " + interviewId));
        studentRepository.findByIdForUpdate(studentId)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found with id: " + studentId));
        interviewRepository.lockById(interviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Interview not found with id: " + interviewId));
        return findDetailedInterviewById(interviewId);
    }

    private Application findDetailedApplicationById(Long applicationId) {
        return applicationRepository.findDetailedById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found with id: " + applicationId));
    }

    private Interview findDetailedInterviewById(Long interviewId) {
        return interviewRepository.findDetailedById(interviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Interview not found with id: " + interviewId));
    }

    private Company requireCompanyByUserId(Long userId) {
        return companyRepository.findDetailedByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Company profile not found for user id: " + userId));
    }

    private Student requireStudentByUserId(Long userId) {
        return studentRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found for user id: " + userId));
    }

    private void verifyCompanyOwnsApplication(Long companyId, Application application) {
        if (!application.getDrive().getCompany().getId().equals(companyId)) {
            throw new ForbiddenOperationException(
                    "You are not authorized to access applications or interviews belonging to another company"
            );
        }
    }

    private void verifyCompanyOwnsDrive(Long companyId, Long driveId) {
        PlacementDrive drive = driveRepository.findDetailedById(driveId)
                .orElseThrow(() -> new ResourceNotFoundException("Placement drive not found with id: " + driveId));
        if (!drive.getCompany().getId().equals(companyId)) {
            throw new ForbiddenOperationException(
                    "You are not authorized to access placement drives belonging to another company"
            );
        }
    }

    private void validateSort(Pageable pageable) {
        SortValidationUtil.validateSort(pageable, ALLOWED_SORT_PROPERTIES, ALLOWED_SORT_LIST);
    }

    private record ValidatedSchedule(String interviewerEmail, String meetingLink, String interviewLocation) {
    }
}
