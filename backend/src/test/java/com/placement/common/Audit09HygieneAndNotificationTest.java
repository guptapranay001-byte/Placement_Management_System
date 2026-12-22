package com.placement.common;

import com.placement.application.dto.ApplicationResponse;
import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.application.service.ApplicationMapper;
import com.placement.application.service.ApplicationService;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.service.OtpEmailService;
import com.placement.auth.service.OtpPersistenceService;
import com.placement.auth.service.OtpService;
import com.placement.company.entity.Company;
import com.placement.company.repository.CompanyRepository;
import com.placement.config.ApplicationProperties;
import com.placement.config.OtpProperties;
import com.placement.interview.entity.Interview;
import com.placement.interview.entity.InterviewFeedback;
import com.placement.interview.entity.InterviewRecommendation;
import com.placement.notification.event.PlacementNotificationEvent;
import com.placement.notification.service.EmailNotificationService;
import com.placement.notification.service.NotificationService;
import com.placement.notification.service.PlacementNotificationListener;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.placement.service.DriveEligibilityCalculator;
import com.placement.resume.repository.ResumeRepository;
import com.placement.security.AdminScopeResolver;
import com.placement.security.BranchAccessService;
import com.placement.student.entity.Student;
import com.placement.student.repository.StudentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class Audit09HygieneAndNotificationTest {

    @Mock
    private ApplicationRepository applicationRepository;
    @Mock
    private StudentRepository studentRepository;
    @Mock
    private PlacementDriveRepository driveRepository;
    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private ResumeRepository resumeRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private AdminScopeResolver adminScopeResolver;
    @Mock
    private NotificationService notificationService;
    @Mock
    private EmailNotificationService emailNotificationService;
    @Mock
    private OtpPersistenceService otpPersistenceService;
    @Mock
    private OtpEmailService otpEmailService;

    @Test
    void applicationService_usesInjectedClockForWithdrawalTimestamp() {
        ZoneId zone = ZoneId.of("Asia/Kolkata");
        Instant fixedInstant = Instant.parse("2026-12-20T10:15:30Z");
        Clock fixedClock = Clock.fixed(fixedInstant, zone);

        ApplicationService service = new ApplicationService(
                applicationRepository,
                studentRepository,
                driveRepository,
                companyRepository,
                resumeRepository,
                new DriveEligibilityCalculator(),
                new ApplicationMapper(),
                new ApplicationProperties(),
                eventPublisher,
                new BranchAccessService(adminScopeResolver),
                fixedClock
        );

        User studentUser = new User();
        studentUser.setId(10L);
        studentUser.setFullName("Asha");
        studentUser.setEmail("asha@jecrc.ac.in");
        studentUser.setRole(UserRole.STUDENT);

        Student student = new Student();
        student.setId(100L);
        student.setUser(studentUser);
        student.setBranch(DepartmentBranch.CSE.getCode());

        Company company = new Company();
        company.setId(20L);
        company.setCompanyName("Acme");

        PlacementDrive drive = new PlacementDrive();
        drive.setId(30L);
        drive.setCompany(company);
        drive.setJobTitle("Engineer");

        Application application = new Application();
        application.setId(40L);
        application.setStudent(student);
        application.setDrive(drive);
        application.setStatus(ApplicationStatus.APPLIED);

        when(studentRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(student));
        when(applicationRepository.findStudentIdById(40L)).thenReturn(Optional.of(100L));
        when(applicationRepository.lockById(40L)).thenReturn(Optional.of(application));
        when(applicationRepository.findDetailedById(40L)).thenReturn(Optional.of(application));
        when(applicationRepository.saveAndFlush(any(Application.class))).thenAnswer(inv -> inv.getArgument(0));

        ApplicationResponse response = service.withdrawMyApplication(10L, 40L);

        assertThat(response.getWithdrawnAt()).isEqualTo(LocalDateTime.ofInstant(fixedInstant, zone));
    }

    @Test
    void placementNotificationListener_retriesOnlyIdempotencyConstraintCollisions() {
        PlacementNotificationListener listener =
                new PlacementNotificationListener(notificationService, emailNotificationService);
        PlacementNotificationEvent event = PlacementNotificationEvent.driveClosed(new PlacementDrive());

        when(notificationService.recordEventNotifications(event))
                .thenThrow(new DataIntegrityViolationException(
                        "Duplicate entry for key 'uk_notifications_recipient_event_key'"
                ))
                .thenReturn(List.of());

        listener.handlePlacementEvent(event);
        verify(notificationService, times(2)).recordEventNotifications(event);

        PlacementNotificationListener nonIdempotencyListener =
                new PlacementNotificationListener(notificationService, emailNotificationService);
        PlacementNotificationEvent otherEvent = PlacementNotificationEvent.driveClosed(new PlacementDrive());
        when(notificationService.recordEventNotifications(otherEvent))
                .thenThrow(new DataIntegrityViolationException("Cannot add or update a child row: foreign key constraint fails"));

        nonIdempotencyListener.handlePlacementEvent(otherEvent);
        verify(notificationService, times(1)).recordEventNotifications(otherEvent);
    }

    @Test
    void interviewOutcomeUpdated_normalizesScoreScaleAndWhitespaceInEventKey() {
        Interview interviewA = buildInterviewWithFeedback(new BigDecimal("8.5"), "  Good   problem\nsolving ");
        Interview interviewB = buildInterviewWithFeedback(new BigDecimal("8.50"), "Good problem solving");

        PlacementNotificationEvent eventA = PlacementNotificationEvent.interviewOutcomeUpdated(interviewA);
        PlacementNotificationEvent eventB = PlacementNotificationEvent.interviewOutcomeUpdated(interviewB);

        assertThat(eventA.getItems()).isNotEmpty();
        assertThat(eventA.getItems().get(0).eventKey())
                .isEqualTo(eventB.getItems().get(0).eventKey());
    }

    @Test
    void otpService_resendOtp_clearsSendStateOnAnyRuntimeException() {
        OtpProperties props = new OtpProperties();
        props.setExpiryMinutes(5);
        props.setResendCooldownSeconds(60);
        OtpService otpService = new OtpService(otpPersistenceService, otpEmailService, props);

        User user = new User();
        user.setId(55L);
        Instant now = Instant.parse("2026-12-20T10:00:00Z");
        OtpPersistenceService.PriorSendState prior =
                new OtpPersistenceService.PriorSendState(null, 0, null);
        OtpPersistenceService.IssuedOtpResult prepared =
                new OtpPersistenceService.IssuedOtpResult(true, user, "123456", now.plusSeconds(300), now, prior);

        when(otpPersistenceService.prepareResendOtp("student@jecrc.ac.in")).thenReturn(prepared);
        org.mockito.Mockito.doThrow(new IllegalStateException("Unexpected mail failure"))
                .when(otpEmailService).sendVerificationOtp(user, "123456");

        assertThatThrownBy(() -> otpService.resendOtp("student@jecrc.ac.in"))
                .isInstanceOf(IllegalStateException.class);

        verify(otpPersistenceService).clearFailedDeliverySendState(55L, now, prior);
    }

    private Interview buildInterviewWithFeedback(BigDecimal score, String strengths) {
        User studentUser = new User();
        studentUser.setId(11L);
        studentUser.setFullName("Student One");
        studentUser.setRole(UserRole.STUDENT);

        Student student = new Student();
        student.setId(101L);
        student.setUser(studentUser);
        student.setBranch(DepartmentBranch.CSE.getCode());

        Company company = new Company();
        company.setId(21L);
        company.setCompanyName("Acme");

        PlacementDrive drive = new PlacementDrive();
        drive.setId(31L);
        drive.setCompany(company);
        drive.setJobTitle("Backend");

        Application application = new Application();
        application.setId(41L);
        application.setStudent(student);
        application.setDrive(drive);

        InterviewFeedback feedback = new InterviewFeedback();
        feedback.setRecommendation(InterviewRecommendation.HIRE);
        feedback.setOverallScore(score);
        feedback.setTechnicalRating(4);
        feedback.setCommunicationRating(4);
        feedback.setProblemSolvingRating(4);
        feedback.setStrengths(strengths);
        feedback.setAreasOfImprovement("  None ");
        feedback.setInterviewRemarks(" Solid\tperformance ");

        Interview interview = new Interview();
        interview.setId(51L);
        interview.setApplication(application);
        interview.setRoundName("Technical");
        interview.setFeedback(feedback);
        return interview;
    }
}
