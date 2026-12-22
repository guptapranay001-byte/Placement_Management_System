package com.placement.common;

import com.placement.application.repository.ApplicationRepository;
import com.placement.application.service.ApplicationMapper;
import com.placement.application.service.ApplicationService;
import com.placement.attendance.dto.BulkAttendanceRequest;
import com.placement.attendance.dto.BulkAttendanceRequest.BulkAttendanceItem;
import com.placement.attendance.entity.AttendanceStatus;
import com.placement.attendance.repository.AttendanceRepository;
import com.placement.attendance.service.AttendanceMapper;
import com.placement.attendance.service.AttendanceService;
import com.placement.auth.entity.UserRole;
import com.placement.auth.service.UserAccountLookupService;
import com.placement.common.exception.BadRequestException;
import com.placement.company.repository.CompanyRepository;
import com.placement.security.AdminScope;
import com.placement.security.AdminScopeResolver;
import com.placement.security.BranchAccessService;
import com.placement.config.ApplicationProperties;
import com.placement.config.InterviewProperties;
import com.placement.config.OfferProperties;
import com.placement.interview.repository.InterviewRepository;
import com.placement.interview.service.InterviewMapper;
import com.placement.interview.service.InterviewService;
import com.placement.notification.dto.CreateAnnouncementRequest;
import com.placement.notification.repository.NotificationAnnouncementRepository;
import com.placement.notification.repository.NotificationRepository;
import com.placement.notification.service.NotificationMapper;
import com.placement.notification.service.NotificationService;
import com.placement.offer.repository.OfferRepository;
import com.placement.offer.service.OfferLetterStorageService;
import com.placement.offer.service.OfferLetterValidator;
import com.placement.offer.service.OfferMapper;
import com.placement.offer.service.OfferService;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.placement.service.DriveEligibilityCalculator;
import com.placement.resume.repository.ResumeRepository;
import com.placement.student.entity.Student;
import com.placement.student.repository.StudentRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class Pt004SortAndBulkValidationTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-21T08:00:00Z"), ZoneOffset.UTC);

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @Mock private ApplicationRepository applicationRepository;
    @Mock private StudentRepository studentRepository;
    @Mock private PlacementDriveRepository driveRepository;
    @Mock private CompanyRepository companyRepository;
    @Mock private ResumeRepository resumeRepository;
    @Mock private DriveEligibilityCalculator eligibilityCalculator;
    @Mock private ApplicationMapper applicationMapper;
    @Mock private ApplicationEventPublisher eventPublisher;

    @Mock private InterviewRepository interviewRepository;
    @Mock private InterviewMapper interviewMapper;

    @Mock private OfferRepository offerRepository;
    @Mock private OfferMapper offerMapper;
    @Mock private OfferLetterValidator offerLetterValidator;
    @Mock private OfferLetterStorageService offerLetterStorageService;

    @Mock private AttendanceRepository attendanceRepository;
    @Mock private UserAccountLookupService userAccountLookupService;
    @Mock private AttendanceMapper attendanceMapper;

    @Mock private NotificationRepository notificationRepository;
    @Mock private NotificationAnnouncementRepository announcementRepository;
    @Mock private NotificationMapper notificationMapper;
    @Mock private AdminScopeResolver adminScopeResolver;

    private BranchAccessService branchAccessService() {
        BranchAccessService service = new BranchAccessService(adminScopeResolver);
        org.mockito.Mockito.lenient().when(adminScopeResolver.resolveForUser(1L))
                .thenReturn(new AdminScope(1L, UserRole.SUPER_ADMIN, null));
        return service;
    }

    @BeforeAll
    static void initValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        if (validatorFactory != null) {
            validatorFactory.close();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void applicationService_acceptsFrontendSortAndRejectsUnknownOrNested() {
        ApplicationService service = new ApplicationService(
                applicationRepository, studentRepository, driveRepository, companyRepository,
                resumeRepository, eligibilityCalculator, applicationMapper,
                new ApplicationProperties(), eventPublisher, branchAccessService(), Clock.systemDefaultZone()
        );
        when(applicationRepository.findSummaryPage(any(Specification.class), any(Pageable.class), anyBoolean()))
                .thenReturn(Page.empty());

        service.listApplicationsForAdmin(
                1L, null, null, null, null, null, null, null, null, null,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "appliedAt"))
        );

        assertThatThrownBy(() -> service.listApplicationsForAdmin(
                1L, null, null, null, null, null, null, null, null, null,
                PageRequest.of(0, 20, Sort.by("unknownField"))
        )).isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> service.listMyApplications(
                1L, null, null,
                PageRequest.of(0, 20, Sort.by("student.user.password"))
        )).isInstanceOf(BadRequestException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void interviewService_acceptsFrontendSortAndRejectsUnknownOrNested() {
        InterviewService service = new InterviewService(
                interviewRepository, applicationRepository, companyRepository,
                studentRepository, driveRepository, new InterviewProperties(),
                interviewMapper, eventPublisher, branchAccessService(), Clock.systemDefaultZone()
        );
        when(interviewRepository.findSummaryPage(any(Specification.class), any(Pageable.class), anyBoolean()))
                .thenReturn(Page.empty());

        service.listInterviewsForAdmin(
                1L, null, null, null, null, null, null, null, null, null, null, null,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "scheduledAt"))
        );

        assertThatThrownBy(() -> service.listInterviewsForAdmin(
                1L, null, null, null, null, null, null, null, null, null, null, null,
                PageRequest.of(0, 20, Sort.by("badSort"))
        )).isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> service.listMyInterviews(
                1L, null, null, null,
                PageRequest.of(0, 20, Sort.by("application.student.cgpa"))
        )).isInstanceOf(BadRequestException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void offerService_acceptsFrontendSortsAndRejectsUnknownOrNested() {
        OfferService service = new OfferService(
                offerRepository, applicationRepository, studentRepository, companyRepository,
                driveRepository, new OfferProperties(), offerLetterValidator,
                offerLetterStorageService, offerMapper, FIXED_CLOCK, eventPublisher, branchAccessService()
        );
        Student student = new Student();
        student.setId(5L);
        when(studentRepository.findByUserId(1L)).thenReturn(Optional.of(student));
        when(offerRepository.findSummaryPage(any(Specification.class), any(Pageable.class), any()))
                .thenReturn(Page.empty());

        service.listOffersForAdmin(
                1L, null, null, null, null, null, null, null, null, null, null, null, null, null,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "updatedAt"))
        );
        service.listMyOffers(
                1L, null,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "offerReleaseDate"))
        );

        assertThatThrownBy(() -> service.listOffersForAdmin(
                1L, null, null, null, null, null, null, null, null, null, null, null, null, null,
                PageRequest.of(0, 20, Sort.by("invalidProp"))
        )).isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> service.listMyOffers(
                1L, null,
                PageRequest.of(0, 20, Sort.by("application.student.user.email"))
        )).isInstanceOf(BadRequestException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void attendanceService_acceptsFrontendSortAndRejectsUnknownOrNested() {
        AttendanceService service = new AttendanceService(
                attendanceRepository, applicationRepository, driveRepository,
                studentRepository, userAccountLookupService, attendanceMapper, FIXED_CLOCK, branchAccessService()
        );
        when(attendanceRepository.findAdminSummaryPage(any(Specification.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        service.listAttendanceForAdmin(
                1L, null, null, null, null, null, null, null,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"))
        );

        assertThatThrownBy(() -> service.listAttendanceForAdmin(
                1L, null, null, null, null, null, null, null,
                PageRequest.of(0, 20, Sort.by("bogus"))
        )).isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> service.listMyAttendance(
                1L, null, null,
                PageRequest.of(0, 20, Sort.by("application.student.cgpa"))
        )).isInstanceOf(BadRequestException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void notificationService_acceptsFrontendSortAndRejectsUnknownOrNested() {
        NotificationService service = new NotificationService(
                notificationRepository, announcementRepository, userAccountLookupService,
                notificationMapper, eventPublisher, FIXED_CLOCK, branchAccessService()
        );
        when(notificationRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(Page.empty());
        when(announcementRepository.findAll(any(Pageable.class)))
                .thenReturn(Page.empty());

        service.listMyNotifications(
                1L, null, null, null, null, null,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"))
        );
        service.listAnnouncementsForAdmin(
                1L, PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"))
        );

        assertThatThrownBy(() -> service.listMyNotifications(
                1L, null, null, null, null, null,
                PageRequest.of(0, 20, Sort.by("recipientUser.password"))
        )).isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> service.listAnnouncementsForAdmin(
                1L, PageRequest.of(0, 20, Sort.by("createdByUser.password"))
        )).isInstanceOf(BadRequestException.class);
    }

    @Test
    void bulkAttendanceRequest_accepts500RecordsAndRejects501() {
        assertThat(validator.validate(buildBulkAttendanceRequest(500))).isEmpty();

        Set<ConstraintViolation<BulkAttendanceRequest>> violations =
                validator.validate(buildBulkAttendanceRequest(501));
        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .contains("attendanceRecords");
    }

    @Test
    void createAnnouncementRequest_accepts500RecipientsAndRejects501() {
        assertThat(validator.validate(buildAnnouncementRequest(500))).isEmpty();

        Set<ConstraintViolation<CreateAnnouncementRequest>> violations =
                validator.validate(buildAnnouncementRequest(501));
        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .contains("recipientUserIds");
    }

    private BulkAttendanceRequest buildBulkAttendanceRequest(int count) {
        BulkAttendanceRequest request = new BulkAttendanceRequest();
        request.setDriveId(1L);
        List<BulkAttendanceItem> items = new ArrayList<>(count);
        for (int i = 1; i <= count; i++) {
            BulkAttendanceItem item = new BulkAttendanceItem();
            item.setApplicationId((long) i);
            item.setStatus(AttendanceStatus.PRESENT);
            items.add(item);
        }
        request.setAttendanceRecords(items);
        return request;
    }

    private CreateAnnouncementRequest buildAnnouncementRequest(int recipientCount) {
        Set<Long> userIds = new LinkedHashSet<>(recipientCount);
        for (long i = 1; i <= recipientCount; i++) {
            userIds.add(i);
        }
        return CreateAnnouncementRequest.builder()
                .title("Drive Update")
                .message("Please review the schedule.")
                .recipientRoles(Set.of(UserRole.STUDENT))
                .recipientUserIds(userIds)
                .build();
    }
}
