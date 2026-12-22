package com.placement.offer.service;

import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.PayloadTooLargeException;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.repository.CompanyRepository;
import com.placement.config.OfferProperties;
import com.placement.offer.dto.*;
import com.placement.offer.entity.Offer;
import com.placement.offer.entity.OfferStatus;
import com.placement.offer.repository.OfferRepository;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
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
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OfferServiceTest {

    private static final byte[] VALID_PDF = (
            "%PDF-1.4\n1 0 obj\n<< /Title (Offer Letter) >>\nendobj\n%%EOF\n"
    ).getBytes(StandardCharsets.UTF_8);

    @TempDir
    Path tempDir;

    @Mock
    private OfferRepository offerRepository;
    @Mock
    private ApplicationRepository applicationRepository;
    @Mock
    private StudentRepository studentRepository;
    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private PlacementDriveRepository driveRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private AdminScopeResolver adminScopeResolver;

    private OfferProperties offerProperties;
    private OfferLetterStorageService letterStorageService;
    private MutableClock mutableClock;
    private OfferService offerService;

    private Student student;
    private Company verifiedCompany;
    private PlacementDrive drive;
    private Application selectedApp;

    @BeforeEach
    void setUp() {
        mutableClock = new MutableClock(LocalDateTime.of(2026, 12, 20, 10, 0, 0));

        offerProperties = new OfferProperties();
        offerProperties.setLetterStorageDir(tempDir.toString());
        offerProperties.setMaxLetterFileSizeBytes(1024L);

        letterStorageService = new OfferLetterStorageService(offerProperties);
        offerService = new OfferService(
                offerRepository,
                applicationRepository,
                studentRepository,
                companyRepository,
                driveRepository,
                offerProperties,
                new OfferLetterValidator(offerProperties),
                letterStorageService,
                new OfferMapper(),
                mutableClock,
                eventPublisher,
                new BranchAccessService(adminScopeResolver)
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

        verifiedCompany = new Company();
        verifiedCompany.setId(5L);
        verifiedCompany.setCompanyName("Acme Corp");
        verifiedCompany.setVerificationStatus(CompanyVerificationStatus.VERIFIED);

        drive = new PlacementDrive();
        drive.setId(50L);
        drive.setCompany(verifiedCompany);
        drive.setJobTitle("Backend Engineer");
        drive.setStatus(DriveStatus.OPEN);

        selectedApp = new Application();
        selectedApp.setId(500L);
        selectedApp.setStudent(student);
        selectedApp.setDrive(drive);
        selectedApp.setStatus(ApplicationStatus.SELECTED);
    }

    @Test
    void createDraftOffer_enforcesSelectionVerificationPlacedRestrictionAndPolicy() {
        CreateOfferRequest req = buildCreateRequest(500L);

        when(applicationRepository.findStudentIdById(500L)).thenReturn(Optional.of(100L));
        when(studentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(student));
        when(applicationRepository.findDetailedById(500L)).thenReturn(Optional.of(selectedApp));

        // Rejects non-SELECTED application
        selectedApp.setStatus(ApplicationStatus.SHORTLISTED);
        assertThatThrownBy(() -> offerService.createOfferByAdmin(1L, req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("SELECTED");

        // Rejects unverified company
        selectedApp.setStatus(ApplicationStatus.SELECTED);
        verifiedCompany.setVerificationStatus(CompanyVerificationStatus.PENDING);
        assertThatThrownBy(() -> offerService.createOfferByAdmin(1L, req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("verified companies");

        // Rejects PLACED student from receiving new offers
        verifiedCompany.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
        student.setPlacementStatus(PlacementStatus.PLACED);
        assertThatThrownBy(() -> offerService.createOfferByAdmin(1L, req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("UNPLACED");

        // Multiple-offer receipt policy check when disabled
        student.setPlacementStatus(PlacementStatus.UNPLACED);
        offerProperties.setAllowMultipleOffers(false);
        when(offerRepository.existsByApplicationId(500L)).thenReturn(false);
        when(offerRepository.existsByApplicationStudentIdAndStatusIn(eq(100L), anyCollection())).thenReturn(true);
        assertThatThrownBy(() -> offerService.createOfferByAdmin(1L, req))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("Multiple offers");

        // Concurrent duplicate application constraint triggers 409 Conflict
        offerProperties.setAllowMultipleOffers(true);
        when(offerRepository.saveAndFlush(any(Offer.class)))
                .thenThrow(new DataIntegrityViolationException("uk_offers_application_id"));
        assertThatThrownBy(() -> offerService.createOfferByAdmin(1L, req))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void createDraftOffer_validatesSalaryAndDates() {
        when(applicationRepository.findStudentIdById(500L)).thenReturn(Optional.of(100L));
        when(studentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(student));
        when(applicationRepository.findDetailedById(500L)).thenReturn(Optional.of(selectedApp));

        CreateOfferRequest zeroCtc = buildCreateRequest(500L);
        zeroCtc.setCtcLpa(BigDecimal.ZERO);
        assertThatThrownBy(() -> offerService.createOfferByAdmin(1L, zeroCtc))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("CTC");

        CreateOfferRequest negativeBonus = buildCreateRequest(500L);
        negativeBonus.setJoiningBonus(new BigDecimal("-5000.00"));
        assertThatThrownBy(() -> offerService.createOfferByAdmin(1L, negativeBonus))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("negative");

        CreateOfferRequest pastExpiry = buildCreateRequest(500L);
        pastExpiry.setOfferExpiryDate(now().minusHours(2));
        assertThatThrownBy(() -> offerService.createOfferByAdmin(1L, pastExpiry))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("future");

        CreateOfferRequest expiryBeforeRelease = buildCreateRequest(500L);
        expiryBeforeRelease.setOfferReleaseDate(now().plusDays(10));
        expiryBeforeRelease.setOfferExpiryDate(now().plusDays(5));
        assertThatThrownBy(() -> offerService.createOfferByAdmin(1L, expiryBeforeRelease))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("after offer release date");

        CreateOfferRequest pastJoining = buildCreateRequest(500L);
        pastJoining.setExpectedJoiningDate(now().toLocalDate().minusDays(1));
        assertThatThrownBy(() -> offerService.createOfferByAdmin(1L, pastJoining))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("in the past");
    }

    @Test
    void releaseAcceptRejectWithdrawAndPolicy_enforceTransitionsAndLocks() {
        Offer offer = buildOffer(900L, OfferStatus.DRAFT);

        when(offerRepository.findStudentIdByOfferId(900L)).thenReturn(Optional.of(100L));
        when(offerRepository.lockOfferById(900L)).thenReturn(Optional.of(offer));
        when(offerRepository.findDetailedById(900L)).thenReturn(Optional.of(offer));
        when(offerRepository.saveAndFlush(any(Offer.class))).thenAnswer(inv -> inv.getArgument(0));
        when(studentRepository.findIdByUserId(10L)).thenReturn(Optional.of(100L));
        when(studentRepository.findByUserId(10L)).thenReturn(Optional.of(student));
        when(studentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(student));
        when(studentRepository.saveAndFlush(any(Student.class))).thenAnswer(inv -> inv.getArgument(0));

        // Student cannot view DRAFT offer
        assertThatThrownBy(() -> offerService.getMyOffer(10L, 900L))
                .isInstanceOf(ForbiddenOperationException.class);

        // Release DRAFT -> PENDING
        OfferResponse released = offerService.releaseOfferByAdmin(1L, 900L);
        assertThat(released.getStatus()).isEqualTo(OfferStatus.PENDING);
        assertThat(released.getOfferReleaseDate()).isNotNull();

        // Cannot modify released PENDING offer via PUT
        assertThatThrownBy(() -> offerService.updateDraftOfferByAdmin(1L, 900L, buildCreateRequest(500L)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("DRAFT");

        // Second acceptance blocked when allowMultipleAcceptances == false
        when(offerRepository.existsByApplicationStudentIdAndStatus(100L, OfferStatus.ACCEPTED)).thenReturn(true);
        assertThatThrownBy(() -> offerService.acceptOffer(10L, 900L, null))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("already accepted");

        // Auto-reject other pending offers when enabled and first acceptance occurs
        when(offerRepository.existsByApplicationStudentIdAndStatus(100L, OfferStatus.ACCEPTED)).thenReturn(false);
        offerProperties.setAutoRejectOtherPendingOffersOnAccept(true);
        Offer otherPending = buildOffer(901L, OfferStatus.PENDING);
        when(offerRepository.findAllByApplicationStudentIdAndStatusAndIdNot(100L, OfferStatus.PENDING, 900L))
                .thenReturn(List.of(otherPending));

        StudentOfferDecisionRequest decision = new StudentOfferDecisionRequest();
        decision.setResponseRemarks("Excited to join!");
        OfferResponse accepted = offerService.acceptOffer(10L, 900L, decision);

        assertThat(accepted.getStatus()).isEqualTo(OfferStatus.ACCEPTED);
        assertThat(accepted.getRespondedAt()).isNotNull();
        assertThat(student.getPlacementStatus()).isEqualTo(PlacementStatus.PLACED);
        assertThat(otherPending.getStatus()).isEqualTo(OfferStatus.REJECTED);

        // Accepted offer cannot be withdrawn or rejected later
        assertThatThrownBy(() -> offerService.withdrawOfferByAdmin(1L, 900L, null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> offerService.rejectOffer(10L, 900L, null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void offerExpiryBoundaries_beforeAtAndAfterDeadlineBehaveConsistentlyAcrossReadsActionsAndScheduler() {
        LocalDateTime exactDeadline = now().plusDays(5);
        Offer offer = buildOffer(900L, OfferStatus.PENDING);
        offer.setOfferExpiryDate(exactDeadline);

        when(offerRepository.findDetailedById(900L)).thenReturn(Optional.of(offer));
        when(offerRepository.findStudentIdByOfferId(900L)).thenReturn(Optional.of(100L));
        when(offerRepository.lockOfferById(900L)).thenReturn(Optional.of(offer));
        when(studentRepository.findIdByUserId(10L)).thenReturn(Optional.of(100L));
        when(studentRepository.findByUserId(10L)).thenReturn(Optional.of(student));
        when(studentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(student));

        // 1. Before expiry: remains PENDING
        mutableClock.setLocalDateTime(exactDeadline.minusSeconds(1));
        assertThat(offerService.getOfferForAdmin(1L, 900L).getStatus()).isEqualTo(OfferStatus.PENDING);
        assertThat(offerService.getMyOffer(10L, 900L).getStatus()).isEqualTo(OfferStatus.PENDING);

        // 2. At exact expiry deadline (now == offerExpiryDate): treated as EXPIRED even before scheduler runs
        mutableClock.setLocalDateTime(exactDeadline);
        assertThat(offerService.getOfferForAdmin(1L, 900L).getStatus()).isEqualTo(OfferStatus.EXPIRED);
        assertThat(offerService.getMyOffer(10L, 900L).getStatus()).isEqualTo(OfferStatus.EXPIRED);

        assertThatThrownBy(() -> offerService.acceptOffer(10L, 900L, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("expired");
        assertThatThrownBy(() -> offerService.rejectOffer(10L, 900L, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("expired");
        assertThatThrownBy(() -> offerService.withdrawOfferByAdmin(1L, 900L, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("EXPIRED");

        // 3. After expiry: scheduler locks overdue PENDING rows and expires them using Clock timestamp
        LocalDateTime afterExpiry = exactDeadline.plusMinutes(5);
        mutableClock.setLocalDateTime(afterExpiry);
        when(offerRepository.findPendingOfferIdsDueForExpiry(afterExpiry)).thenReturn(List.of(900L));
        when(offerRepository.findDetailedById(900L)).thenReturn(Optional.of(offer));
        when(offerRepository.saveAndFlush(any(Offer.class))).thenAnswer(inv -> inv.getArgument(0));
        OfferExpiryScheduler scheduler = new OfferExpiryScheduler(offerService);
        scheduler.expireOverdueOffers();
        verify(offerRepository).findPendingOfferIdsDueForExpiry(afterExpiry);
        verify(studentRepository, atLeastOnce()).findByIdForUpdate(100L);
        verify(offerRepository, atLeastOnce()).lockOfferById(900L);
        verify(eventPublisher).publishEvent(any(com.placement.notification.event.PlacementNotificationEvent.class));
        assertThat(offer.getStatus()).isEqualTo(OfferStatus.EXPIRED);

        // 4. Terminal / DRAFT statuses never report EXPIRED on read even after expiry date
        Offer accepted = buildOffer(902L, OfferStatus.ACCEPTED);
        accepted.setOfferExpiryDate(exactDeadline.minusDays(1));
        assertThat(accepted.effectiveStatus(afterExpiry)).isEqualTo(OfferStatus.ACCEPTED);

        Offer rejected = buildOffer(903L, OfferStatus.REJECTED);
        rejected.setOfferExpiryDate(exactDeadline.minusDays(1));
        assertThat(rejected.effectiveStatus(afterExpiry)).isEqualTo(OfferStatus.REJECTED);

        Offer withdrawn = buildOffer(904L, OfferStatus.WITHDRAWN);
        withdrawn.setOfferExpiryDate(exactDeadline.minusDays(1));
        assertThat(withdrawn.effectiveStatus(afterExpiry)).isEqualTo(OfferStatus.WITHDRAWN);
    }

    @Test
    void rejectingOrWithdrawingAnotherOffer_neverDowngradesPlacedStudent() {
        student.setPlacementStatus(PlacementStatus.PLACED);
        Offer secondPending = buildOffer(905L, OfferStatus.PENDING);

        when(studentRepository.findIdByUserId(10L)).thenReturn(Optional.of(100L));
        when(studentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(student));
        when(offerRepository.findStudentIdByOfferId(905L)).thenReturn(Optional.of(100L));
        when(offerRepository.lockOfferById(905L)).thenReturn(Optional.of(secondPending));
        when(offerRepository.findDetailedById(905L)).thenReturn(Optional.of(secondPending));
        when(offerRepository.saveAndFlush(any(Offer.class))).thenAnswer(inv -> inv.getArgument(0));

        OfferResponse rejected = offerService.rejectOffer(10L, 905L, null);
        assertThat(rejected.getStatus()).isEqualTo(OfferStatus.REJECTED);
        assertThat(student.getPlacementStatus()).isEqualTo(PlacementStatus.PLACED);

        secondPending.setStatus(OfferStatus.PENDING);
        OfferResponse withdrawn = offerService.withdrawOfferByAdmin(1L, 905L, null);
        assertThat(withdrawn.getStatus()).isEqualTo(OfferStatus.WITHDRAWN);
        assertThat(student.getPlacementStatus()).isEqualTo(PlacementStatus.PLACED);
    }

    @Test
    void expirePendingOffers_skipsOfferTransitionedBeforeLockAcquisitionWithoutEmittingExpiryEvent() {
        LocalDateTime cutoff = now();
        Offer accepted = buildOffer(906L, OfferStatus.ACCEPTED);
        accepted.setOfferExpiryDate(cutoff.minusMinutes(1));

        when(offerRepository.findPendingOfferIdsDueForExpiry(cutoff)).thenReturn(List.of(906L));
        when(offerRepository.findStudentIdByOfferId(906L)).thenReturn(Optional.of(100L));
        when(studentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(student));
        when(offerRepository.lockOfferById(906L)).thenReturn(Optional.of(accepted));
        when(offerRepository.findDetailedById(906L)).thenReturn(Optional.of(accepted));

        int expired = offerService.expirePendingOffers();

        assertThat(expired).isZero();
        verify(offerRepository, never()).saveAndFlush(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void offerLetterUploadReplaceValidationAndCleanup_workAtomically() throws Exception {
        Offer draft = buildOffer(900L, OfferStatus.DRAFT);
        when(offerRepository.findStudentIdByOfferId(900L)).thenReturn(Optional.of(100L));
        when(studentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(student));
        when(offerRepository.lockOfferById(900L)).thenReturn(Optional.of(draft));
        when(offerRepository.findDetailedById(900L)).thenReturn(Optional.of(draft));
        when(offerRepository.saveAndFlush(any(Offer.class))).thenAnswer(inv -> inv.getArgument(0));

        MockMultipartFile spoofed = new MockMultipartFile("file", "offer.pdf", MediaType.APPLICATION_PDF_VALUE, "not pdf".getBytes());
        assertThatThrownBy(() -> offerService.uploadOfferLetterByAdmin(1L, 900L, spoofed))
                .isInstanceOf(BadRequestException.class);

        InOrder lockOrder = inOrder(offerRepository, studentRepository);
        lockOrder.verify(offerRepository).findStudentIdByOfferId(900L);
        lockOrder.verify(studentRepository).findByIdForUpdate(100L);
        lockOrder.verify(offerRepository).lockOfferById(900L);
        lockOrder.verify(offerRepository).findDetailedById(900L);

        MockMultipartFile oversized = new MockMultipartFile("file", "big.pdf", MediaType.APPLICATION_PDF_VALUE, new byte[2048]);
        assertThatThrownBy(() -> offerService.uploadOfferLetterByAdmin(1L, 900L, oversized))
                .isInstanceOf(PayloadTooLargeException.class);

        MockMultipartFile v1 = new MockMultipartFile("file", "../evil/offer_v1.pdf", MediaType.APPLICATION_PDF_VALUE, VALID_PDF);
        OfferResponse afterV1 = offerService.uploadOfferLetterByAdmin(1L, 900L, v1);
        assertThat(afterV1.isOfferLetterAvailable()).isTrue();
        assertThat(afterV1.getOfferLetterOriginalFilename()).isEqualTo("offer_v1.pdf");
        String firstKey = draft.getOfferLetterStorageKey();
        assertThat(Files.exists(letterStorageService.getRootLocation().resolve(firstKey))).isTrue();

        MockMultipartFile v2 = new MockMultipartFile("file", "offer_v2.pdf", MediaType.APPLICATION_PDF_VALUE, VALID_PDF);
        offerService.uploadOfferLetterByAdmin(1L, 900L, v2);
        String secondKey = draft.getOfferLetterStorageKey();
        assertThat(Files.exists(letterStorageService.getRootLocation().resolve(firstKey))).isFalse();
        assertThat(Files.exists(letterStorageService.getRootLocation().resolve(secondKey))).isTrue();

        offerService.deleteDraftOfferByAdmin(1L, 900L);
        assertThat(Files.exists(letterStorageService.getRootLocation().resolve(secondKey))).isFalse();
    }

    @Test
    void crossCompanyOfferAccess_isRejected() {
        Company otherCompany = new Company();
        otherCompany.setId(9L);
        Offer acmeOffer = buildOffer(900L, OfferStatus.DRAFT);

        when(companyRepository.findDetailedByUserId(99L)).thenReturn(Optional.of(otherCompany));
        when(offerRepository.findDetailedById(900L)).thenReturn(Optional.of(acmeOffer));

        assertThatThrownBy(() -> offerService.getOfferForCompany(99L, 900L))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void deleteDraftOfferByCompany_enforcesLocksOwnershipDraftStatusAndDeletesPdf() throws Exception {
        Offer draft = buildOffer(910L, OfferStatus.DRAFT);
        when(companyRepository.findDetailedByUserId(20L)).thenReturn(Optional.of(verifiedCompany));
        when(offerRepository.findStudentIdByOfferId(910L)).thenReturn(Optional.of(100L));
        when(studentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(student));
        when(offerRepository.lockOfferById(910L)).thenReturn(Optional.of(draft));
        when(offerRepository.findDetailedById(910L)).thenReturn(Optional.of(draft));
        when(offerRepository.saveAndFlush(any(Offer.class))).thenAnswer(inv -> inv.getArgument(0));

        MockMultipartFile pdf = new MockMultipartFile("file", "draft.pdf", MediaType.APPLICATION_PDF_VALUE, VALID_PDF);
        offerService.uploadOfferLetterByCompany(20L, 910L, pdf);
        String storageKey = draft.getOfferLetterStorageKey();
        assertThat(Files.exists(letterStorageService.getRootLocation().resolve(storageKey))).isTrue();

        // Cross-company rejection before deletion
        Company otherCompany = new Company();
        otherCompany.setId(9L);
        when(companyRepository.findDetailedByUserId(99L)).thenReturn(Optional.of(otherCompany));
        assertThatThrownBy(() -> offerService.deleteDraftOfferByCompany(99L, 910L))
                .isInstanceOf(ForbiddenOperationException.class);
        verify(offerRepository, never()).delete(any(Offer.class));
        assertThat(Files.exists(letterStorageService.getRootLocation().resolve(storageKey))).isTrue();

        // Non-DRAFT rejection
        draft.setStatus(OfferStatus.PENDING);
        assertThatThrownBy(() -> offerService.deleteDraftOfferByCompany(20L, 910L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("DRAFT");
        verify(offerRepository, never()).delete(any(Offer.class));

        // Owned DRAFT deletion enforces lock order and removes PDF
        draft.setStatus(OfferStatus.DRAFT);
        clearInvocations(studentRepository, offerRepository);
        when(offerRepository.findStudentIdByOfferId(910L)).thenReturn(Optional.of(100L));
        when(studentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(student));
        when(offerRepository.lockOfferById(910L)).thenReturn(Optional.of(draft));
        when(offerRepository.findDetailedById(910L)).thenReturn(Optional.of(draft));

        offerService.deleteDraftOfferByCompany(20L, 910L);

        InOrder order = inOrder(offerRepository, studentRepository);
        order.verify(offerRepository).findStudentIdByOfferId(910L);
        order.verify(studentRepository).findByIdForUpdate(100L);
        order.verify(offerRepository).lockOfferById(910L);
        order.verify(offerRepository).findDetailedById(910L);
        order.verify(offerRepository).delete(draft);
        order.verify(offerRepository).flush();
        assertThat(Files.exists(letterStorageService.getRootLocation().resolve(storageKey))).isFalse();
    }

    private LocalDateTime now() {
        return LocalDateTime.now(mutableClock);
    }

    private CreateOfferRequest buildCreateRequest(long applicationId) {
        CreateOfferRequest req = new CreateOfferRequest();
        req.setApplicationId(applicationId);
        req.setJobTitle("Backend Engineer");
        req.setEmploymentType(EmploymentType.FULL_TIME);
        req.setWorkLocation("Bengaluru");
        req.setCtcLpa(new BigDecimal("18.50"));
        req.setBaseSalary(new BigDecimal("1500000.00"));
        req.setJoiningBonus(new BigDecimal("200000.00"));
        req.setPerformanceBonus(new BigDecimal("150000.00"));
        req.setOfferExpiryDate(now().plusDays(7));
        req.setExpectedJoiningDate(now().toLocalDate().plusDays(30));
        req.setRecruiterRemarks("Selected after final panel");
        return req;
    }

    private Offer buildOffer(long id, OfferStatus status) {
        Offer offer = new Offer();
        offer.setId(id);
        offer.setApplication(selectedApp);
        offer.setJobTitle("Backend Engineer");
        offer.setEmploymentType(EmploymentType.FULL_TIME);
        offer.setWorkLocation("Bengaluru");
        offer.setCtcLpa(new BigDecimal("18.50"));
        offer.setOfferExpiryDate(now().plusDays(7));
        offer.setExpectedJoiningDate(now().toLocalDate().plusDays(30));
        offer.setStatus(status);
        return offer;
    }

    private static final class MutableClock extends Clock {
        private final ZoneId zone = ZoneOffset.UTC;
        private Instant currentInstant;

        MutableClock(LocalDateTime initialTime) {
            this.currentInstant = initialTime.toInstant(ZoneOffset.UTC);
        }

        void setLocalDateTime(LocalDateTime dateTime) {
            this.currentInstant = dateTime.toInstant(ZoneOffset.UTC);
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return currentInstant;
        }
    }
}
