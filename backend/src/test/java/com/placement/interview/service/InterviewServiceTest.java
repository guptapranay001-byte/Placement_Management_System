package com.placement.interview.service;

import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.repository.CompanyRepository;
import com.placement.config.InterviewProperties;
import com.placement.interview.dto.*;
import com.placement.interview.entity.*;
import com.placement.interview.repository.InterviewRepository;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.security.AdminScope;
import com.placement.security.AdminScopeResolver;
import com.placement.security.BranchAccessService;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InterviewServiceTest {

    @Mock
    private InterviewRepository interviewRepository;
    @Mock
    private ApplicationRepository applicationRepository;
    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private StudentRepository studentRepository;
    @Mock
    private PlacementDriveRepository driveRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private AdminScopeResolver adminScopeResolver;

    private InterviewProperties interviewProperties;
    private InterviewService interviewService;

    private Student student;
    private Company acme;
    private PlacementDrive acmeDrive;
    private Application activeApplication;

    @BeforeEach
    void setUp() {
        interviewProperties = new InterviewProperties();
        interviewProperties.setMaxDurationMinutes(240);
        interviewService = new InterviewService(
                interviewRepository,
                applicationRepository,
                companyRepository,
                studentRepository,
                driveRepository,
                interviewProperties,
                new InterviewMapper(),
                eventPublisher,
                new BranchAccessService(adminScopeResolver),
                Clock.systemDefaultZone()
        );
        lenient().when(adminScopeResolver.resolveForUser(1L))
                .thenReturn(new AdminScope(1L, UserRole.SUPER_ADMIN, null));

        User studentUser = new User();
        studentUser.setId(10L);
        studentUser.setFullName("Ishita Verma");
        studentUser.setEmail("ishita@college.edu");
        studentUser.setRole(UserRole.STUDENT);

        student = new Student();
        student.setId(100L);
        student.setUser(studentUser);
        student.setEnrollmentNumber("23BCON100");
        student.setVerificationStatus(VerificationStatus.VERIFIED);
        student.setPlacementStatus(PlacementStatus.UNPLACED);

        acme = new Company();
        acme.setId(5L);
        acme.setCompanyName("Acme Corp");
        acme.setVerificationStatus(CompanyVerificationStatus.VERIFIED);

        acmeDrive = new PlacementDrive();
        acmeDrive.setId(50L);
        acmeDrive.setCompany(acme);
        acmeDrive.setJobTitle("Backend Engineer");
        acmeDrive.setStatus(DriveStatus.OPEN);

        activeApplication = new Application();
        activeApplication.setId(500L);
        activeApplication.setStudent(student);
        activeApplication.setDrive(acmeDrive);
        activeApplication.setStatus(ApplicationStatus.SHORTLISTED);
    }

    @Test
    void scheduleInterviewByCompany_succeedsAndNormalizesFields() {
        LocalDateTime future = LocalDateTime.now().plusDays(2);
        ScheduleInterviewRequest req = buildScheduleRequest(500L, 1, future, 60, InterviewMode.ONLINE);

        when(companyRepository.findDetailedByUserId(20L)).thenReturn(Optional.of(acme));
        when(applicationRepository.findStudentIdById(500L)).thenReturn(Optional.of(100L));
        when(studentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(student));
        when(applicationRepository.findDetailedById(500L)).thenReturn(Optional.of(activeApplication));
        when(interviewRepository.existsDuplicateRound(eq(500L), eq(1), anyCollection(), isNull())).thenReturn(false);
        when(interviewRepository.findActiveInterviewsForStudent(eq(100L), anyCollection(), isNull())).thenReturn(List.of());
        when(interviewRepository.saveAndFlush(any(Interview.class))).thenAnswer(inv -> {
            Interview i = inv.getArgument(0);
            i.setId(900L);
            return i;
        });

        InterviewResponse res = interviewService.scheduleInterviewByCompany(20L, req);

        assertThat(res.getId()).isEqualTo(900L);
        assertThat(res.getStatus()).isEqualTo(InterviewStatus.SCHEDULED);
        assertThat(res.getInterviewerEmail()).isEqualTo("panel@acme.com");
        assertThat(res.getMeetingLink()).isEqualTo("https://meet.acme.com/room-1");
        assertThat(res.getInterviewLocation()).isNull();
    }

    @Test
    void scheduleInterview_rejectsInvalidApplicationStatusAndCrossCompanyAccess() {
        LocalDateTime future = LocalDateTime.now().plusDays(2);
        ScheduleInterviewRequest req = buildScheduleRequest(500L, 1, future, 60, InterviewMode.ONLINE);

        activeApplication.setStatus(ApplicationStatus.WITHDRAWN);
        when(applicationRepository.findStudentIdById(500L)).thenReturn(Optional.of(100L));
        when(studentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(student));
        when(applicationRepository.findDetailedById(500L)).thenReturn(Optional.of(activeApplication));

        assertThatThrownBy(() -> interviewService.scheduleInterviewByAdmin(1L, req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("WITHDRAWN");

        activeApplication.setStatus(ApplicationStatus.REJECTED);
        assertThatThrownBy(() -> interviewService.scheduleInterviewByAdmin(1L, req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("REJECTED");

        // PLACED student cannot receive new interviews
        activeApplication.setStatus(ApplicationStatus.SHORTLISTED);
        student.setPlacementStatus(PlacementStatus.PLACED);
        assertThatThrownBy(() -> interviewService.scheduleInterviewByAdmin(1L, req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("UNPLACED");

        student.setPlacementStatus(PlacementStatus.UNPLACED);
        Company beta = new Company();
        beta.setId(9L);
        when(companyRepository.findDetailedByUserId(99L)).thenReturn(Optional.of(beta));

        assertThatThrownBy(() -> interviewService.scheduleInterviewByCompany(99L, req))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void scheduleValidation_rejectsPastDateInvalidDurationAndInvalidModeFields() {
        when(applicationRepository.findStudentIdById(500L)).thenReturn(Optional.of(100L));
        when(studentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(student));
        when(applicationRepository.findDetailedById(500L)).thenReturn(Optional.of(activeApplication));

        ScheduleInterviewRequest pastReq = buildScheduleRequest(500L, 1, LocalDateTime.now().minusMinutes(5), 60, InterviewMode.ONLINE);
        assertThatThrownBy(() -> interviewService.scheduleInterviewByAdmin(1L, pastReq))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("in the future");

        ScheduleInterviewRequest longReq = buildScheduleRequest(500L, 1, LocalDateTime.now().plusDays(1), 300, InterviewMode.ONLINE);
        assertThatThrownBy(() -> interviewService.scheduleInterviewByAdmin(1L, longReq))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("between 1 and 240");

        ScheduleInterviewRequest badLinkReq = buildScheduleRequest(500L, 1, LocalDateTime.now().plusDays(1), 45, InterviewMode.ONLINE);
        badLinkReq.setMeetingLink("not-a-valid-url");
        assertThatThrownBy(() -> interviewService.scheduleInterviewByAdmin(1L, badLinkReq))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("http:// or https://");

        ScheduleInterviewRequest noLocationReq = buildScheduleRequest(500L, 1, LocalDateTime.now().plusDays(1), 45, InterviewMode.OFFLINE);
        noLocationReq.setInterviewLocation(" ");
        assertThatThrownBy(() -> interviewService.scheduleInterviewByAdmin(1L, noLocationReq))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("OFFLINE");
    }

    @Test
    void scheduleInterview_preventsDuplicateRoundsAndScheduleOverlaps() {
        LocalDateTime slotStart = LocalDateTime.now().plusDays(2).withHour(10).withMinute(0);
        ScheduleInterviewRequest req = buildScheduleRequest(500L, 1, slotStart, 60, InterviewMode.ONLINE);

        when(applicationRepository.findStudentIdById(500L)).thenReturn(Optional.of(100L));
        when(studentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(student));
        when(applicationRepository.findDetailedById(500L)).thenReturn(Optional.of(activeApplication));
        when(interviewRepository.existsDuplicateRound(eq(500L), eq(1), anyCollection(), isNull())).thenReturn(true);

        assertThatThrownBy(() -> interviewService.scheduleInterviewByAdmin(1L, req))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("round 1");

        // Conflict with overlapping time interval across drives for the same applicant
        when(interviewRepository.existsDuplicateRound(eq(500L), eq(2), anyCollection(), isNull())).thenReturn(false);
        Interview existing = new Interview();
        existing.setId(77L);
        existing.setScheduledAt(slotStart.plusMinutes(30));
        existing.setDurationMinutes(45);
        existing.setStatus(InterviewStatus.SCHEDULED);
        when(interviewRepository.findActiveInterviewsForStudent(eq(100L), anyCollection(), isNull()))
                .thenReturn(List.of(existing));

        req.setRoundNumber(2);
        assertThatThrownBy(() -> interviewService.scheduleInterviewByAdmin(1L, req))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("conflicting interview");
    }

    @Test
    void statusTransitionsAndFeedbackSubmission_enforceLifecycleRules() {
        Interview interview = new Interview();
        interview.setId(900L);
        interview.setApplication(activeApplication);
        interview.setRoundName("Tech Round 1");
        interview.setRoundNumber(1);
        interview.setInterviewType(InterviewType.TECHNICAL);
        interview.setInterviewMode(InterviewMode.ONLINE);
        interview.setScheduledAt(LocalDateTime.now().plusDays(2));
        interview.setDurationMinutes(60);
        interview.setMeetingLink("https://meet.acme.com/r1");
        interview.setInterviewerName("Arjun Rao");
        interview.setInterviewerEmail("arjun@acme.com");
        interview.setStatus(InterviewStatus.CANCELLED);

        when(interviewRepository.findStudentIdByInterviewId(900L)).thenReturn(Optional.of(100L));
        when(studentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(student));
        when(interviewRepository.lockById(900L)).thenReturn(Optional.of(interview));
        when(interviewRepository.findDetailedById(900L)).thenReturn(Optional.of(interview));
        when(interviewRepository.saveAndFlush(any(Interview.class))).thenAnswer(inv -> inv.getArgument(0));

        // Cancelled interview must not become COMPLETED
        UpdateInterviewStatusRequest completeReq = new UpdateInterviewStatusRequest();
        completeReq.setStatus(InterviewStatus.COMPLETED);
        assertThatThrownBy(() -> interviewService.updateInterviewStatusByAdmin(1L, 900L, completeReq))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Cancelled");

        InOrder lockOrder = inOrder(interviewRepository, studentRepository);
        lockOrder.verify(interviewRepository).findStudentIdByInterviewId(900L);
        lockOrder.verify(studentRepository).findByIdForUpdate(100L);
        lockOrder.verify(interviewRepository).lockById(900L);
        lockOrder.verify(interviewRepository).findDetailedById(900L);

        // Cancelled interview rejects feedback
        InterviewFeedbackRequest feedbackReq = buildFeedbackRequest();
        assertThatThrownBy(() -> interviewService.submitFeedbackByAdmin(1L, 900L, feedbackReq))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("CANCELLED");

        // Completed interview accepts & retains feedback
        interview.setStatus(InterviewStatus.SCHEDULED);
        interviewService.updateInterviewStatusByAdmin(1L, 900L, completeReq);
        InterviewResponse withFeedback = interviewService.submitFeedbackByAdmin(1L, 900L, feedbackReq);
        assertThat(withFeedback.getStatus()).isEqualTo(InterviewStatus.COMPLETED);
        assertThat(withFeedback.isFeedbackSubmitted()).isTrue();
        assertThat(withFeedback.getInterviewScore()).isEqualByComparingTo("91.50");
        assertThat(withFeedback.getFeedback().getRecommendation()).isEqualTo(InterviewRecommendation.STRONG_HIRE);
    }

    @Test
    void updateAndDeleteInterview_acquireStudentBeforeInterviewLock() {
        Interview interview = new Interview();
        interview.setId(900L);
        interview.setApplication(activeApplication);
        interview.setRoundName("Tech Round 1");
        interview.setRoundNumber(1);
        interview.setInterviewType(InterviewType.TECHNICAL);
        interview.setInterviewMode(InterviewMode.ONLINE);
        interview.setScheduledAt(LocalDateTime.now().plusDays(2));
        interview.setDurationMinutes(60);
        interview.setMeetingLink("https://meet.acme.com/r1");
        interview.setInterviewerName("Arjun Rao");
        interview.setInterviewerEmail("arjun@acme.com");
        interview.setStatus(InterviewStatus.SCHEDULED);

        when(interviewRepository.findStudentIdByInterviewId(900L)).thenReturn(Optional.of(100L));
        when(studentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(student));
        when(interviewRepository.lockById(900L)).thenReturn(Optional.of(interview));
        when(interviewRepository.findDetailedById(900L)).thenReturn(Optional.of(interview));
        when(interviewRepository.existsDuplicateRound(eq(500L), eq(1), anyCollection(), eq(900L))).thenReturn(false);
        when(interviewRepository.findActiveInterviewsForStudent(eq(100L), anyCollection(), eq(900L)))
                .thenReturn(List.of());
        when(interviewRepository.saveAndFlush(any(Interview.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateInterviewRequest updateReq = new UpdateInterviewRequest();
        updateReq.setRoundName("Tech Round 1 Rescheduled");
        updateReq.setRoundNumber(1);
        updateReq.setInterviewType(InterviewType.TECHNICAL);
        updateReq.setInterviewMode(InterviewMode.ONLINE);
        updateReq.setScheduledAt(LocalDateTime.now().plusDays(4));
        updateReq.setDurationMinutes(45);
        updateReq.setMeetingLink("https://meet.acme.com/r1-updated");
        updateReq.setInterviewerName("Arjun Rao");
        updateReq.setInterviewerEmail("arjun@acme.com");

        InterviewResponse updated = interviewService.updateInterviewByAdmin(1L, 900L, updateReq);
        assertThat(updated.getStatus()).isEqualTo(InterviewStatus.RESCHEDULED);

        interviewService.deleteInterviewByAdmin(1L, 900L);

        InOrder inOrder = inOrder(interviewRepository, studentRepository);
        inOrder.verify(interviewRepository).findStudentIdByInterviewId(900L);
        inOrder.verify(studentRepository).findByIdForUpdate(100L);
        inOrder.verify(interviewRepository).lockById(900L);
        inOrder.verify(interviewRepository).findDetailedById(900L);
        inOrder.verify(interviewRepository).delete(interview);
    }

    @Test
    void studentOwnershipAndConfidentialFeedbackMasking_areEnforced() {
        Interview interview = new Interview();
        interview.setId(900L);
        interview.setApplication(activeApplication);
        interview.setRoundName("Tech Round 1");
        interview.setRoundNumber(1);
        interview.setInterviewType(InterviewType.TECHNICAL);
        interview.setInterviewMode(InterviewMode.ONLINE);
        interview.setScheduledAt(LocalDateTime.now().plusDays(1));
        interview.setDurationMinutes(45);
        interview.setMeetingLink("https://meet.acme.com/r1");
        interview.setInterviewerName("Panelist");
        interview.setInterviewerEmail("secret@acme.com");
        interview.setInternalRemarks("Confidential note");
        interview.setStatus(InterviewStatus.COMPLETED);

        InterviewFeedback feedback = new InterviewFeedback();
        feedback.setOverallScore(new BigDecimal("85.00"));
        feedback.setRecommendation(InterviewRecommendation.HIRE);
        feedback.setStrengths("Solid Java");
        feedback.setSubmittedAt(LocalDateTime.now());
        interview.setFeedback(feedback);

        Student otherStudent = new Student();
        otherStudent.setId(999L);

        when(studentRepository.findByUserId(10L)).thenReturn(Optional.of(student));
        when(studentRepository.findByUserId(88L)).thenReturn(Optional.of(otherStudent));
        when(interviewRepository.findDetailedById(900L)).thenReturn(Optional.of(interview));

        InterviewResponse studentView = interviewService.getMyInterview(10L, 900L);
        assertThat(studentView.getFeedback()).isNull();
        assertThat(studentView.getInterviewScore()).isNull();
        assertThat(studentView.getInternalRemarks()).isNull();
        assertThat(studentView.getInterviewerEmail()).isNull();
        assertThat(studentView.getMeetingLink()).isEqualTo("https://meet.acme.com/r1");

        assertThatThrownBy(() -> interviewService.getMyInterview(88L, 900L))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    private ScheduleInterviewRequest buildScheduleRequest(
            long applicationId,
            int roundNumber,
            LocalDateTime scheduledAt,
            int durationMinutes,
            InterviewMode mode
    ) {
        ScheduleInterviewRequest req = new ScheduleInterviewRequest();
        req.setApplicationId(applicationId);
        req.setRoundName("Round " + roundNumber);
        req.setRoundNumber(roundNumber);
        req.setInterviewType(InterviewType.TECHNICAL);
        req.setInterviewMode(mode);
        req.setScheduledAt(scheduledAt);
        req.setDurationMinutes(durationMinutes);
        if (mode == InterviewMode.ONLINE) {
            req.setMeetingLink("https://meet.acme.com/room-1");
        } else {
            req.setInterviewLocation("Placement Block Room 204");
        }
        req.setInterviewerName("Sonia Rao");
        req.setInterviewerEmail("  Panel@Acme.com ");
        req.setInternalRemarks("Focus on concurrency");
        return req;
    }

    private InterviewFeedbackRequest buildFeedbackRequest() {
        InterviewFeedbackRequest req = new InterviewFeedbackRequest();
        req.setTechnicalRating(9);
        req.setCommunicationRating(9);
        req.setProblemSolvingRating(9);
        req.setOverallScore(new BigDecimal("91.50"));
        req.setStrengths("Strong distributed systems fundamentals");
        req.setAreasOfImprovement("Clarify edge constraints earlier");
        req.setInterviewRemarks("Proceed to offer stage");
        req.setRecommendation(InterviewRecommendation.STRONG_HIRE);
        return req;
    }
}
