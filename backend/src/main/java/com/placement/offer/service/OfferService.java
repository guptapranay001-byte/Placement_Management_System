package com.placement.offer.service;

import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.common.response.PagedResponse;
import com.placement.common.util.PdfFileSupport;
import com.placement.common.util.SortValidationUtil;
import com.placement.common.util.TransactionFileCleanup;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.repository.CompanyRepository;
import com.placement.config.OfferProperties;
import com.placement.notification.event.PlacementNotificationEvent;
import com.placement.offer.dto.*;
import com.placement.offer.entity.Offer;
import com.placement.offer.entity.OfferStatus;
import com.placement.offer.repository.OfferRepository;
import com.placement.offer.repository.OfferSpecifications;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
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
import org.springframework.core.io.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Business logic for offer creation, draft editing, release, scheduled/on-read expiry,
 * withdrawal, deletion, private offer-letter PDF storage, multiple-offer policy, and
 * transactional student acceptance with pessimistic concurrency locking.
 */
@Service
@RequiredArgsConstructor
public class OfferService {

    private static final List<OfferStatus> ACTIVE_OR_ACCEPTED_OFFER_STATUSES = List.of(
            OfferStatus.DRAFT,
            OfferStatus.PENDING,
            OfferStatus.ACCEPTED
    );

    private static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of(
            "id",
            "jobTitle",
            "employmentType",
            "workLocation",
            "ctcLpa",
            "baseSalary",
            "offerReleaseDate",
            "offerExpiryDate",
            "expectedJoiningDate",
            "status",
            "respondedAt",
            "withdrawnAt",
            "createdAt",
            "updatedAt"
    );

    private static final String ALLOWED_SORT_LIST =
            "id, jobTitle, employmentType, workLocation, ctcLpa, baseSalary, offerReleaseDate, offerExpiryDate, expectedJoiningDate, status, respondedAt, withdrawnAt, createdAt, updatedAt";

    private final OfferRepository offerRepository;
    private final ApplicationRepository applicationRepository;
    private final StudentRepository studentRepository;
    private final CompanyRepository companyRepository;
    private final PlacementDriveRepository driveRepository;
    private final OfferProperties offerProperties;
    private final OfferLetterValidator letterValidator;
    private final OfferLetterStorageService letterStorageService;
    private final OfferMapper offerMapper;
    private final Clock clock;
    private final ApplicationEventPublisher eventPublisher;
    private final BranchAccessService branchAccessService;

    // --- Scheduled Expiry ---

    @Transactional
    public int expirePendingOffers() {
        LocalDateTime cutoff = now();
        List<Long> candidateOfferIds = offerRepository.findPendingOfferIdsDueForExpiry(cutoff);
        if (candidateOfferIds == null || candidateOfferIds.isEmpty()) {
            return 0;
        }

        int expiredCount = 0;
        for (Long offerId : candidateOfferIds) {
            Optional<Long> studentIdOpt = offerRepository.findStudentIdByOfferId(offerId);
            if (studentIdOpt.isEmpty()) {
                continue;
            }
            if (studentRepository.findByIdForUpdate(studentIdOpt.get()).isEmpty()) {
                continue;
            }
            if (offerRepository.lockOfferById(offerId).isEmpty()) {
                continue;
            }
            Optional<Offer> detailedOpt = offerRepository.findDetailedById(offerId);
            if (detailedOpt.isEmpty()) {
                continue;
            }
            Offer offer = detailedOpt.get();
            if (offer.getStatus() == OfferStatus.PENDING && offer.isExpiredAt(cutoff)) {
                offer.setStatus(OfferStatus.EXPIRED);
                offer.setUpdatedAt(cutoff);
                Offer saved = offerRepository.saveAndFlush(offer);
                eventPublisher.publishEvent(PlacementNotificationEvent.offerExpired(saved));
                expiredCount++;
            }
        }
        return expiredCount;
    }

    // --- Admin Operations ---

    @Transactional
    public OfferResponse createOfferByAdmin(Long actingUserId, CreateOfferRequest request) {
        branchAccessService.requireSuperAdmin(actingUserId);
        Application application = lockStudentAndLoadApplication(request.getApplicationId());
        return createDraftOfferCore(application, request);
    }

    @Transactional(readOnly = true)
    public PagedResponse<OfferSummaryResponse> listOffersForAdmin(
            Long actingUserId,
            Long studentId,
            Long companyId,
            Long driveId,
            OfferStatus status,
            EmploymentType employmentType,
            BigDecimal minCtcLpa,
            BigDecimal maxCtcLpa,
            LocalDateTime releaseFrom,
            LocalDateTime releaseTo,
            LocalDateTime expiryFrom,
            LocalDateTime expiryTo,
            String search,
            String branch,
            Pageable pageable
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        String effectiveBranch = branchAccessService.resolveBranchFilter(scope, branch);
        validateSort(pageable);
        validateFilterRanges(minCtcLpa, maxCtcLpa, releaseFrom, releaseTo, expiryFrom, expiryTo);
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
        LocalDateTime referenceTime = now();
        Specification<Offer> spec = OfferSpecifications.filterForAdmin(
                studentId, companyId, driveId, status, employmentType, minCtcLpa, maxCtcLpa,
                releaseFrom, releaseTo, expiryFrom, expiryTo, search, effectiveBranch, referenceTime
        );
        Page<OfferSummaryResponse> page = offerRepository.findSummaryPage(spec, pageable, referenceTime);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public OfferResponse getOfferForAdmin(Long actingUserId, Long offerId) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        Offer offer = findDetailedOfferById(offerId);
        branchAccessService.assertCanAccessStudentBranch(scope, offer.getApplication().getStudent().getBranch());
        return offerMapper.toResponse(offer, now());
    }

    @Transactional
    public OfferResponse updateDraftOfferByAdmin(Long actingUserId, Long offerId, UpdateOfferRequest request) {
        branchAccessService.requireSuperAdmin(actingUserId);
        Offer offer = lockStudentThenOffer(offerId);
        return updateDraftOfferCore(offer, request);
    }

    @Transactional
    public OfferResponse releaseOfferByAdmin(Long actingUserId, Long offerId) {
        branchAccessService.requireSuperAdmin(actingUserId);
        Offer offer = lockStudentThenOffer(offerId);
        return releaseOfferCore(offer);
    }

    @Transactional
    public OfferResponse withdrawOfferByAdmin(Long actingUserId, Long offerId, WithdrawOfferRequest request) {
        branchAccessService.requireSuperAdmin(actingUserId);
        Offer offer = lockStudentThenOffer(offerId);
        return withdrawOfferCore(offer, request);
    }

    @Transactional
    public void deleteDraftOfferByAdmin(Long actingUserId, Long offerId) {
        branchAccessService.requireSuperAdmin(actingUserId);
        Offer offer = lockStudentThenOffer(offerId);
        deleteDraftOfferCore(offer);
    }

    @Transactional
    public OfferResponse uploadOfferLetterByAdmin(Long actingUserId, Long offerId, MultipartFile file) {
        branchAccessService.requireSuperAdmin(actingUserId);
        Offer offer = lockStudentThenOffer(offerId);
        return uploadOfferLetterCore(offer, file);
    }

    @Transactional(readOnly = true)
    public OfferLetterDownloadPayload downloadOfferLetterByAdmin(Long actingUserId, Long offerId) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        Offer offer = findDetailedOfferById(offerId);
        branchAccessService.assertCanAccessStudentBranch(scope, offer.getApplication().getStudent().getBranch());
        return buildDownloadPayload(offer);
    }

    // --- Company Operations ---

    @Transactional
    public OfferResponse createOfferByCompany(Long companyUserId, CreateOfferRequest request) {
        Company company = requireCompanyByUserId(companyUserId);
        Application application = lockStudentAndLoadApplication(request.getApplicationId());
        verifyCompanyOwnsApplication(company.getId(), application);
        return createDraftOfferCore(application, request);
    }

    @Transactional(readOnly = true)
    public PagedResponse<OfferSummaryResponse> listOffersForCompany(
            Long companyUserId,
            Long driveId,
            OfferStatus status,
            EmploymentType employmentType,
            BigDecimal minCtcLpa,
            BigDecimal maxCtcLpa,
            LocalDateTime releaseFrom,
            LocalDateTime releaseTo,
            LocalDateTime expiryFrom,
            LocalDateTime expiryTo,
            String search,
            Pageable pageable
    ) {
        validateSort(pageable);
        validateFilterRanges(minCtcLpa, maxCtcLpa, releaseFrom, releaseTo, expiryFrom, expiryTo);
        Company company = requireCompanyByUserId(companyUserId);
        if (driveId != null) {
            verifyCompanyOwnsDrive(company.getId(), driveId);
        }

        LocalDateTime referenceTime = now();
        Specification<Offer> spec = OfferSpecifications.filterForCompany(
                company.getId(), driveId, status, employmentType, minCtcLpa, maxCtcLpa,
                releaseFrom, releaseTo, expiryFrom, expiryTo, search, referenceTime
        );
        Page<OfferSummaryResponse> page = offerRepository.findSummaryPage(spec, pageable, referenceTime);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public OfferResponse getOfferForCompany(Long companyUserId, Long offerId) {
        Company company = requireCompanyByUserId(companyUserId);
        Offer offer = findDetailedOfferById(offerId);
        verifyCompanyOwnsOffer(company.getId(), offer);
        return offerMapper.toResponse(offer, now());
    }

    @Transactional
    public OfferResponse updateDraftOfferByCompany(Long companyUserId, Long offerId, UpdateOfferRequest request) {
        Company company = requireCompanyByUserId(companyUserId);
        Offer offer = lockStudentThenOffer(offerId);
        verifyCompanyOwnsOffer(company.getId(), offer);
        return updateDraftOfferCore(offer, request);
    }

    @Transactional
    public OfferResponse releaseOfferByCompany(Long companyUserId, Long offerId) {
        Company company = requireCompanyByUserId(companyUserId);
        Offer offer = lockStudentThenOffer(offerId);
        verifyCompanyOwnsOffer(company.getId(), offer);
        return releaseOfferCore(offer);
    }

    @Transactional
    public OfferResponse withdrawOfferByCompany(
            Long companyUserId,
            Long offerId,
            WithdrawOfferRequest request
    ) {
        Company company = requireCompanyByUserId(companyUserId);
        Offer offer = lockStudentThenOffer(offerId);
        verifyCompanyOwnsOffer(company.getId(), offer);
        return withdrawOfferCore(offer, request);
    }

    @Transactional
    public void deleteDraftOfferByCompany(Long companyUserId, Long offerId) {
        Company company = requireCompanyByUserId(companyUserId);
        Offer offer = lockStudentThenOffer(offerId);
        verifyCompanyOwnsOffer(company.getId(), offer);
        deleteDraftOfferCore(offer);
    }

    @Transactional
    public OfferResponse uploadOfferLetterByCompany(Long companyUserId, Long offerId, MultipartFile file) {
        Company company = requireCompanyByUserId(companyUserId);
        Offer offer = lockStudentThenOffer(offerId);
        verifyCompanyOwnsOffer(company.getId(), offer);
        return uploadOfferLetterCore(offer, file);
    }

    @Transactional(readOnly = true)
    public OfferLetterDownloadPayload downloadOfferLetterByCompany(Long companyUserId, Long offerId) {
        Company company = requireCompanyByUserId(companyUserId);
        Offer offer = findDetailedOfferById(offerId);
        verifyCompanyOwnsOffer(company.getId(), offer);
        return buildDownloadPayload(offer);
    }

    // --- Student Operations ---

    @Transactional(readOnly = true)
    public PagedResponse<OfferSummaryResponse> listMyOffers(Long userId, OfferStatus status, Pageable pageable) {
        validateSort(pageable);
        Student student = requireStudentByUserId(userId);
        LocalDateTime referenceTime = now();
        Specification<Offer> spec = OfferSpecifications.filterForStudent(student.getId(), status, referenceTime);
        Page<OfferSummaryResponse> page = offerRepository.findSummaryPage(spec, pageable, referenceTime);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public OfferResponse getMyOffer(Long userId, Long offerId) {
        Student student = requireStudentByUserId(userId);
        Offer offer = findDetailedOfferById(offerId);
        verifyStudentOwnershipAndReleased(student.getId(), offer);
        return offerMapper.toResponse(offer, now());
    }

    @Transactional
    public OfferResponse acceptOffer(Long userId, Long offerId, StudentOfferDecisionRequest request) {
        LocalDateTime currentNow = now();
        Student lockedStudent = lockStudentById(requireStudentIdByUserId(userId));
        Offer offer = lockAndLoadDetailedOffer(offerId);

        verifyStudentOwnershipAndReleased(lockedStudent.getId(), offer);
        validatePendingAndNotExpired(offer, currentNow, "accepted");

        if (lockedStudent.getPlacementStatus() == PlacementStatus.OPTED_OUT) {
            throw new BadRequestException("Students who have opted out of placement cannot accept offers");
        }

        if (!offerProperties.isAllowMultipleAcceptances()
                && offerRepository.existsByApplicationStudentIdAndStatus(lockedStudent.getId(), OfferStatus.ACCEPTED)) {
            throw new DuplicateResourceException(
                    "Multiple offer acceptance is prohibited by placement policy; you have already accepted an offer"
            );
        }

        offer.setStatus(OfferStatus.ACCEPTED);
        offer.setRespondedAt(currentNow);
        offer.setStudentResponseRemarks(extractStudentRemarks(request));

        lockedStudent.setPlacementStatus(PlacementStatus.PLACED);
        studentRepository.saveAndFlush(lockedStudent);

        List<Offer> autoRejectedOffers = new ArrayList<>();
        if (offerProperties.isAutoRejectOtherPendingOffersOnAccept()) {
            List<Offer> otherPendingOffers = offerRepository.findAllByApplicationStudentIdAndStatusAndIdNot(
                    lockedStudent.getId(), OfferStatus.PENDING, offer.getId()
            );
            for (Offer pending : otherPendingOffers) {
                if (!pending.isExpiredAt(currentNow)) {
                    pending.setStatus(OfferStatus.REJECTED);
                    pending.setRespondedAt(currentNow);
                    pending.setStudentResponseRemarks("Automatically rejected upon accepting another offer");
                    autoRejectedOffers.add(pending);
                }
            }
            if (!otherPendingOffers.isEmpty()) {
                offerRepository.saveAllAndFlush(otherPendingOffers);
            }
        }

        Offer saved = offerRepository.saveAndFlush(offer);
        eventPublisher.publishEvent(PlacementNotificationEvent.offerAccepted(saved));
        for (Offer autoRejected : autoRejectedOffers) {
            eventPublisher.publishEvent(PlacementNotificationEvent.offerRejected(autoRejected));
        }
        return offerMapper.toResponse(saved, currentNow);
    }

    @Transactional
    public OfferResponse rejectOffer(Long userId, Long offerId, StudentOfferDecisionRequest request) {
        LocalDateTime currentNow = now();
        Student lockedStudent = lockStudentById(requireStudentIdByUserId(userId));
        Offer offer = lockAndLoadDetailedOffer(offerId);

        verifyStudentOwnershipAndReleased(lockedStudent.getId(), offer);
        validatePendingAndNotExpired(offer, currentNow, "rejected");

        offer.setStatus(OfferStatus.REJECTED);
        offer.setRespondedAt(currentNow);
        offer.setStudentResponseRemarks(extractStudentRemarks(request));

        Offer saved = offerRepository.saveAndFlush(offer);
        eventPublisher.publishEvent(PlacementNotificationEvent.offerRejected(saved));
        return offerMapper.toResponse(saved, currentNow);
    }

    @Transactional(readOnly = true)
    public OfferLetterDownloadPayload downloadMyOfferLetter(Long userId, Long offerId) {
        Student student = requireStudentByUserId(userId);
        Offer offer = findDetailedOfferById(offerId);
        verifyStudentOwnershipAndReleased(student.getId(), offer);
        return buildDownloadPayload(offer);
    }

    // --- Shared Core Workflows & Validation ---

    private OfferResponse createDraftOfferCore(Application application, CreateOfferRequest request) {
        LocalDateTime currentNow = now();
        validateApplicationEligibleForOffer(application);
        validateOfferPayload(request, currentNow);

        if (offerRepository.existsByApplicationId(application.getId())) {
            throw new DuplicateResourceException("An offer already exists for application id: " + application.getId());
        }

        Long studentId = application.getStudent().getId();
        if (!offerProperties.isAllowMultipleOffers()
                && offerRepository.existsByApplicationStudentIdAndStatusIn(studentId, ACTIVE_OR_ACCEPTED_OFFER_STATUSES)) {
            throw new DuplicateResourceException(
                    "Multiple offers are disabled by placement policy and the student already holds an active or accepted offer"
            );
        }

        Offer offer = new Offer();
        offer.setApplication(application);
        offer.setStatus(OfferStatus.DRAFT);
        offerMapper.applyRequest(offer, request);

        try {
            Offer saved = offerRepository.saveAndFlush(offer);
            return offerMapper.toResponse(saved, currentNow);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException("An offer already exists for application id: " + application.getId());
        }
    }

    private OfferResponse updateDraftOfferCore(Offer offer, UpdateOfferRequest request) {
        LocalDateTime currentNow = now();
        if (!offer.getStatus().isDraft()) {
            throw new BadRequestException("Only DRAFT offers can be modified (current status: " + offer.getStatus() + ")");
        }
        validateOfferPayload(request, currentNow);
        offerMapper.applyRequest(offer, request);
        Offer saved = offerRepository.saveAndFlush(offer);
        return offerMapper.toResponse(saved, currentNow);
    }

    private OfferResponse releaseOfferCore(Offer offer) {
        LocalDateTime currentNow = now();
        if (!offer.getStatus().canRelease()) {
            throw new BadRequestException("Only DRAFT offers can be released (current status: " + offer.getStatus() + ")");
        }
        validateApplicationEligibleForOffer(offer.getApplication());

        if (!offer.getOfferExpiryDate().isAfter(currentNow)) {
            throw new BadRequestException("Cannot release an offer whose expiry date has already passed");
        }

        offer.setOfferReleaseDate(currentNow);
        offer.setStatus(OfferStatus.PENDING);
        Offer saved = offerRepository.saveAndFlush(offer);
        eventPublisher.publishEvent(PlacementNotificationEvent.offerReleased(saved));
        return offerMapper.toResponse(saved, currentNow);
    }

    private OfferResponse withdrawOfferCore(Offer offer, WithdrawOfferRequest request) {
        LocalDateTime currentNow = now();
        OfferStatus effective = offer.effectiveStatus(currentNow);
        if (!effective.canWithdraw()) {
            throw new BadRequestException("Cannot withdraw an offer with status: " + effective);
        }
        boolean notifyStudent = (effective == OfferStatus.PENDING);
        offer.setStatus(OfferStatus.WITHDRAWN);
        offer.setWithdrawnAt(currentNow);
        if (request != null && request.getRemarks() != null) {
            String trimmed = request.getRemarks().trim();
            if (!trimmed.isEmpty()) {
                offer.setRecruiterRemarks(trimmed);
            }
        }
        Offer saved = offerRepository.saveAndFlush(offer);
        eventPublisher.publishEvent(PlacementNotificationEvent.offerWithdrawn(saved, notifyStudent));
        return offerMapper.toResponse(saved, currentNow);
    }

    private void deleteDraftOfferCore(Offer offer) {
        if (!offer.getStatus().isDraft()) {
            throw new BadRequestException("Only DRAFT offers can be deleted (current status: " + offer.getStatus() + ")");
        }
        String storageKey = offer.getOfferLetterStorageKey();
        offerRepository.delete(offer);
        offerRepository.flush();
        if (storageKey != null && !storageKey.isBlank()) {
            TransactionFileCleanup.runAfterCommit(() -> letterStorageService.deleteRequired(storageKey));
        }
    }

    private OfferResponse uploadOfferLetterCore(Offer offer, MultipartFile file) {
        LocalDateTime currentNow = now();
        OfferStatus effective = offer.effectiveStatus(currentNow);
        if (!effective.canModifyOfferLetter()) {
            throw new BadRequestException(
                    "Offer letter can only be uploaded or replaced for DRAFT or PENDING offers (current status: "
                            + effective + ")"
            );
        }

        PdfFileSupport.ValidatedPdf validated = letterValidator.validate(file);
        PdfFileSupport.StoredPdf stored = letterStorageService.storePdf(offer.getId(), validated.content());
        String previousStorageKey = offer.getOfferLetterStorageKey();

        boolean syncActive = TransactionSynchronizationManager.isSynchronizationActive();
        if (syncActive) {
            TransactionFileCleanup.runOnRollback(() -> letterStorageService.deleteQuietly(stored.storageKey()));
        }

        try {
            offer.setOfferLetterOriginalFilename(validated.originalFilename());
            offer.setOfferLetterStorageFilename(stored.storageFilename());
            offer.setOfferLetterStorageKey(stored.storageKey());
            offer.setOfferLetterContentType(validated.contentType());
            offer.setOfferLetterFileSize(validated.fileSize());

            Offer saved = offerRepository.saveAndFlush(offer);
            if (previousStorageKey != null && !previousStorageKey.isBlank()
                    && !previousStorageKey.equals(stored.storageKey())) {
                TransactionFileCleanup.runAfterCommit(() -> letterStorageService.deleteQuietly(previousStorageKey));
            }
            return offerMapper.toResponse(saved, currentNow);
        } catch (RuntimeException ex) {
            if (!syncActive) {
                letterStorageService.deleteQuietly(stored.storageKey());
            }
            throw ex;
        }
    }

    private OfferLetterDownloadPayload buildDownloadPayload(Offer offer) {
        if (offer.getOfferLetterStorageKey() == null || offer.getOfferLetterStorageKey().isBlank()) {
            throw new ResourceNotFoundException("No offer letter PDF has been uploaded for offer id: " + offer.getId());
        }
        Resource resource = letterStorageService.loadAsResource(offer.getOfferLetterStorageKey());
        return new OfferLetterDownloadPayload(
                resource,
                offer.getOfferLetterOriginalFilename(),
                offer.getOfferLetterContentType(),
                offer.getOfferLetterFileSize()
        );
    }

    private void validateApplicationEligibleForOffer(Application application) {
        if (application.getStatus() != ApplicationStatus.SELECTED) {
            throw new BadRequestException(
                    "Offers can only be created or released for SELECTED applications (current status: "
                            + application.getStatus() + ")"
            );
        }
        PlacementDrive drive = application.getDrive();
        if (drive.getStatus() == DriveStatus.CANCELLED) {
            throw new BadRequestException("Cannot issue an offer for a cancelled placement drive");
        }
        Company company = drive.getCompany();
        if (company.getVerificationStatus() != CompanyVerificationStatus.VERIFIED) {
            throw new BadRequestException("Only verified companies can issue placement offers");
        }
        Student student = application.getStudent();
        if (student.getVerificationStatus() != VerificationStatus.VERIFIED) {
            throw new BadRequestException("Student profile must be VERIFIED to receive a placement offer");
        }
        if (student.getPlacementStatus() != PlacementStatus.UNPLACED) {
            throw new BadRequestException(
                    "Only UNPLACED students can receive new offers (current status: " + student.getPlacementStatus() + ")"
            );
        }
    }

    private void validateOfferPayload(UpdateOfferRequest request, LocalDateTime referenceTime) {
        if (request.getCtcLpa() == null || request.getCtcLpa().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("CTC (LPA) must be positive");
        }
        validateNonNegativeOptional(request.getBaseSalary(), "Base salary");
        validateNonNegativeOptional(request.getJoiningBonus(), "Joining bonus");
        validateNonNegativeOptional(request.getPerformanceBonus(), "Performance bonus");

        if (!request.getOfferExpiryDate().isAfter(referenceTime)) {
            throw new BadRequestException("Offer expiry date must be in the future");
        }
        if (request.getOfferReleaseDate() != null
                && !request.getOfferExpiryDate().isAfter(request.getOfferReleaseDate())) {
            throw new BadRequestException("Offer expiry date must be after offer release date");
        }
        if (request.getExpectedJoiningDate().isBefore(referenceTime.toLocalDate())) {
            throw new BadRequestException("Expected joining date cannot be in the past");
        }
        if (request.getOfferReleaseDate() != null
                && request.getExpectedJoiningDate().isBefore(request.getOfferReleaseDate().toLocalDate())) {
            throw new BadRequestException("Expected joining date must not be before offer release date");
        }
    }

    private void validateNonNegativeOptional(BigDecimal value, String fieldLabel) {
        if (value != null && value.compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException(fieldLabel + " must not be negative");
        }
    }

    private void validatePendingAndNotExpired(Offer offer, LocalDateTime referenceTime, String actionVerb) {
        OfferStatus effective = offer.effectiveStatus(referenceTime);
        if (effective == OfferStatus.EXPIRED) {
            throw new BadRequestException("Offer has expired and cannot be " + actionVerb);
        }
        if (!effective.canRespond()) {
            throw new BadRequestException(
                    "Only PENDING offers can be " + actionVerb + " (current status: " + effective + ")"
            );
        }
    }

    private void validateFilterRanges(
            BigDecimal minCtcLpa,
            BigDecimal maxCtcLpa,
            LocalDateTime releaseFrom,
            LocalDateTime releaseTo,
            LocalDateTime expiryFrom,
            LocalDateTime expiryTo
    ) {
        if (minCtcLpa != null && maxCtcLpa != null && minCtcLpa.compareTo(maxCtcLpa) > 0) {
            throw new BadRequestException("minCtcLpa must not be greater than maxCtcLpa");
        }
        if (releaseFrom != null && releaseTo != null && releaseFrom.isAfter(releaseTo)) {
            throw new BadRequestException("releaseFrom must not be after releaseTo");
        }
        if (expiryFrom != null && expiryTo != null && expiryFrom.isAfter(expiryTo)) {
            throw new BadRequestException("expiryFrom must not be after expiryTo");
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private Application lockStudentAndLoadApplication(Long applicationId) {
        Long studentId = applicationRepository.findStudentIdById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found with id: " + applicationId));
        lockStudentById(studentId);
        return findDetailedApplicationById(applicationId);
    }

    private Offer lockStudentThenOffer(Long offerId) {
        Long studentId = offerRepository.findStudentIdByOfferId(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found with id: " + offerId));
        lockStudentById(studentId);
        return lockAndLoadDetailedOffer(offerId);
    }

    private Application findDetailedApplicationById(Long applicationId) {
        return applicationRepository.findDetailedById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found with id: " + applicationId));
    }

    private Offer findDetailedOfferById(Long offerId) {
        return offerRepository.findDetailedById(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found with id: " + offerId));
    }

    private Offer lockOfferById(Long offerId) {
        return offerRepository.lockOfferById(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found with id: " + offerId));
    }

    private Offer lockAndLoadDetailedOffer(Long offerId) {
        lockOfferById(offerId);
        return findDetailedOfferById(offerId);
    }

    private Student lockStudentById(Long studentId) {
        return studentRepository.findByIdForUpdate(studentId)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found with id: " + studentId));
    }

    private Long requireStudentIdByUserId(Long userId) {
        return studentRepository.findIdByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found for user id: " + userId));
    }

    private Student requireStudentByUserId(Long userId) {
        return studentRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found for user id: " + userId));
    }

    private Company requireCompanyByUserId(Long userId) {
        return companyRepository.findDetailedByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Company profile not found for user id: " + userId));
    }

    private void verifyCompanyOwnsApplication(Long companyId, Application application) {
        if (!application.getDrive().getCompany().getId().equals(companyId)) {
            throw new ForbiddenOperationException(
                    "You are not authorized to issue or access offers for another company's placement drive"
            );
        }
    }

    private void verifyCompanyOwnsOffer(Long companyId, Offer offer) {
        verifyCompanyOwnsApplication(companyId, offer.getApplication());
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

    private void verifyStudentOwnershipAndReleased(Long studentId, Offer offer) {
        if (!offer.getApplication().getStudent().getId().equals(studentId)) {
            throw new ForbiddenOperationException("You are not authorized to access another student's offer");
        }
        if (offer.getStatus().isDraft()) {
            throw new ForbiddenOperationException("This offer has not been released to you yet");
        }
    }

    private String extractStudentRemarks(StudentOfferDecisionRequest request) {
        if (request == null || request.getResponseRemarks() == null) {
            return null;
        }
        String trimmed = request.getResponseRemarks().trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void validateSort(Pageable pageable) {
        SortValidationUtil.validateSort(pageable, ALLOWED_SORT_PROPERTIES, ALLOWED_SORT_LIST);
    }
}
