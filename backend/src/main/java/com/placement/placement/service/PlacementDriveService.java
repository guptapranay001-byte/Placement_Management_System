package com.placement.placement.service;

import com.placement.application.repository.ApplicationRepository;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.common.response.PagedResponse;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.repository.CompanyRepository;
import com.placement.placement.dto.*;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.placement.repository.PlacementDriveSpecifications;
import com.placement.security.AdminScope;
import com.placement.security.BranchAccessService;
import com.placement.student.entity.Student;
import com.placement.student.repository.StudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;

/**
 * Business logic for creating, moderating, browsing, and evaluating eligibility for placement drives.
 */
@Service
@RequiredArgsConstructor
public class PlacementDriveService {

    static final Set<String> ALLOWED_ADMIN_SORT_PROPERTIES = Set.of(
            "id",
            "jobTitle",
            "jobLocation",
            "workMode",
            "employmentType",
            "ctcLpa",
            "stipendMonthly",
            "minCgpa",
            "maxActiveBacklogs",
            "vacancies",
            "applicationOpeningDate",
            "applicationClosingDate",
            "status",
            "createdAt",
            "updatedAt",
            "company.companyName"
    );

    static final Set<String> ALLOWED_OPEN_SORT_PROPERTIES = Set.of(
            "id",
            "jobTitle",
            "jobLocation",
            "workMode",
            "employmentType",
            "ctcLpa",
            "stipendMonthly",
            "minCgpa",
            "maxActiveBacklogs",
            "vacancies",
            "applicationOpeningDate",
            "applicationClosingDate",
            "createdAt",
            "updatedAt",
            "company.companyName"
    );

    private static final String ALLOWED_ADMIN_SORT_LIST =
            "id, jobTitle, jobLocation, workMode, employmentType, ctcLpa, stipendMonthly, minCgpa, maxActiveBacklogs, vacancies, applicationOpeningDate, applicationClosingDate, status, createdAt, updatedAt, company.companyName";

    private static final String ALLOWED_OPEN_SORT_LIST =
            "id, jobTitle, jobLocation, workMode, employmentType, ctcLpa, stipendMonthly, minCgpa, maxActiveBacklogs, vacancies, applicationOpeningDate, applicationClosingDate, createdAt, updatedAt, company.companyName";

    private final PlacementDriveRepository driveRepository;
    private final CompanyRepository companyRepository;
    private final StudentRepository studentRepository;
    private final PlacementDriveMapper driveMapper;
    private final DriveEligibilityCalculator eligibilityCalculator;
    private final BranchAccessService branchAccessService;
    private final ApplicationRepository applicationRepository;

    @Transactional
    public PlacementDriveResponse createDrive(PlacementDriveRequest request) {
        LocalDateTime now = LocalDateTime.now();
        Company company = requireEligibleCompany(request.getCompanyId());

        DriveStatus initialStatus = request.getStatus() != null ? request.getStatus() : DriveStatus.DRAFT;
        if (initialStatus != DriveStatus.DRAFT && initialStatus != DriveStatus.OPEN) {
            throw new BadRequestException("New placement drives can only be created with DRAFT or OPEN status");
        }

        validateDates(request.getApplicationOpeningDate(), request.getApplicationClosingDate(), now, true);
        validateCompensation(request);

        PlacementDrive drive = new PlacementDrive();
        driveMapper.applyRequest(drive, company, request);
        drive.setStatus(initialStatus);

        PlacementDrive saved = driveRepository.save(drive);
        return driveMapper.toResponse(saved, now);
    }

    @Transactional(readOnly = true)
    public PagedResponse<PlacementDriveSummaryResponse> listDrivesForAdmin(
            Long actingUserId,
            Long companyId,
            DriveStatus status,
            WorkMode workMode,
            EmploymentType employmentType,
            String branch,
            Integer graduationYear,
            BigDecimal minCtcLpa,
            String search,
            Pageable pageable
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        String effectiveBranch = branchAccessService.resolveBranchFilter(scope, branch);
        validateSort(pageable, ALLOWED_ADMIN_SORT_PROPERTIES, ALLOWED_ADMIN_SORT_LIST);
        LocalDateTime now = LocalDateTime.now();
        Specification<PlacementDrive> spec = PlacementDriveSpecifications.filterForAdmin(
                companyId, status, workMode, employmentType, effectiveBranch, graduationYear, minCtcLpa, search
        );
        Page<PlacementDriveSummaryResponse> page = driveRepository.findAll(spec, pageable)
                .map(drive -> driveMapper.toSummaryResponse(drive, now));
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public PlacementDriveResponse getDriveById(Long actingUserId, Long driveId) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        PlacementDrive drive = findDetailedDriveById(driveId);
        if (scope.isBranchAdmin() && (drive.getEligibleBranches() == null || drive.getEligibleBranches().isEmpty())) {
            throw new ForbiddenOperationException(
                    "Access denied: placement drive is not eligible for your assigned department branch"
            );
        }
        branchAccessService.assertCanAccessDriveBranches(scope, drive.getEligibleBranches());
        return driveMapper.toResponse(drive, LocalDateTime.now());
    }

    @Transactional
    public PlacementDriveResponse updateDrive(Long driveId, PlacementDriveRequest request) {
        LocalDateTime now = LocalDateTime.now();
        PlacementDrive drive = findDetailedDriveById(driveId);
        if (drive.getStatus() == DriveStatus.COMPLETED || drive.getStatus() == DriveStatus.CANCELLED) {
            throw new BadRequestException("Completed or cancelled placement drives cannot be updated");
        }

        Company company = requireEligibleCompany(request.getCompanyId());
        DriveStatus targetStatus = request.getStatus() != null ? request.getStatus() : drive.getStatus();
        validateStatusTransition(drive.getStatus(), targetStatus, company, request.getApplicationClosingDate(), now);

        boolean requireFutureClosing = targetStatus == DriveStatus.OPEN || targetStatus == DriveStatus.DRAFT;
        validateDates(request.getApplicationOpeningDate(), request.getApplicationClosingDate(), now, requireFutureClosing);
        validateCompensation(request);

        driveMapper.applyRequest(drive, company, request);
        drive.setStatus(targetStatus);

        PlacementDrive saved = driveRepository.save(drive);
        return driveMapper.toResponse(saved, now);
    }

    @Transactional
    public PlacementDriveResponse updateDriveStatus(Long driveId, DriveStatusUpdateRequest request) {
        LocalDateTime now = LocalDateTime.now();
        PlacementDrive drive = findDetailedDriveById(driveId);
        DriveStatus targetStatus = request.getStatus();

        validateStatusTransition(
                drive.getStatus(),
                targetStatus,
                drive.getCompany(),
                drive.getApplicationClosingDate(),
                now
        );

        drive.setStatus(targetStatus);
        PlacementDrive saved = driveRepository.save(drive);
        return driveMapper.toResponse(saved, now);
    }

    @Transactional
    public void deleteDrive(Long driveId) {
        PlacementDrive drive = driveRepository.lockById(driveId)
                .orElseThrow(() -> new ResourceNotFoundException("Placement drive not found with id: " + driveId));

        if (applicationRepository.existsByDriveId(driveId)) {
            throw new DuplicateResourceException("Cannot delete placement drive because applications exist");
        }

        driveRepository.delete(drive);
        driveRepository.flush();
    }

    @Transactional(readOnly = true)
    public PagedResponse<PlacementDriveSummaryResponse> listOpenDrivesForStudent(
            Long studentUserId,
            WorkMode workMode,
            EmploymentType employmentType,
            String branch,
            Integer graduationYear,
            String search,
            Pageable pageable
    ) {
        validateSort(pageable, ALLOWED_OPEN_SORT_PROPERTIES, ALLOWED_OPEN_SORT_LIST);

        Student student = studentRepository.findDetailedByUserId(studentUserId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Student profile not found. Please complete your student profile before browsing placement drives"
                ));

        DepartmentBranch authoritativeBranch = requireAuthoritativeStudentBranch(student);

        if (branch != null && !branch.isBlank()) {
            DepartmentBranch requestedBranch = DepartmentBranch.fromCode(branch)
                    .orElseThrow(() -> new ForbiddenOperationException(
                            "Access denied: requested branch is outside your assigned department branch"
                    ));
            if (requestedBranch != authoritativeBranch) {
                throw new ForbiddenOperationException(
                        "Access denied: you are not authorized to browse placement drives for branch "
                                + requestedBranch.getCode()
                );
            }
        }

        LocalDateTime now = LocalDateTime.now();
        Specification<PlacementDrive> spec = PlacementDriveSpecifications.filterOpenForStudents(
                now, workMode, employmentType, authoritativeBranch.getCode(), graduationYear, search
        );
        Page<PlacementDriveSummaryResponse> page = driveRepository.findAll(spec, pageable)
                .map(drive -> driveMapper.toSummaryResponse(drive, now));
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public PlacementDriveResponse getOpenDriveByIdForStudent(Long studentUserId, Long driveId) {
        Student student = studentRepository.findDetailedByUserId(studentUserId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Student profile not found. Please complete your student profile before viewing placement drives"
                ));

        DepartmentBranch authoritativeBranch = requireAuthoritativeStudentBranch(student);
        PlacementDrive drive = findDetailedDriveById(driveId);
        LocalDateTime now = LocalDateTime.now();

        boolean companyEligible = drive.getCompany() != null
                && drive.getCompany().getVerificationStatus() == CompanyVerificationStatus.VERIFIED
                && drive.getCompany().getUser() != null
                && drive.getCompany().getUser().isEnabled();
        boolean branchAllowed = isStudentBranchInDrive(authoritativeBranch, drive.getEligibleBranches());

        if (!drive.isApplicationWindowOpen(now) || !companyEligible || !branchAllowed) {
            throw new ForbiddenOperationException(
                    "This placement drive is not available to your branch or is currently closed"
            );
        }

        return driveMapper.toResponse(drive, now);
    }

    @Transactional(readOnly = true)
    public DriveEligibilityResponse checkEligibility(Long userId, Long driveId) {
        Student student = studentRepository.findDetailedByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Student profile not found. Please complete your student profile before checking eligibility"
                ));
        DepartmentBranch authoritativeBranch = requireAuthoritativeStudentBranch(student);

        PlacementDrive drive = findDetailedDriveById(driveId);
        if (drive.getStatus() == DriveStatus.DRAFT || drive.getStatus() == DriveStatus.CANCELLED) {
            throw new ForbiddenOperationException("This placement drive is not available to students");
        }
        if (!isStudentBranchInDrive(authoritativeBranch, drive.getEligibleBranches())) {
            throw new ForbiddenOperationException(
                    "Access denied: this placement drive is not open to your branch"
            );
        }

        return eligibilityCalculator.evaluate(student, drive, LocalDateTime.now());
    }

    @Transactional
    public int closeExpiredOpenDrives() {
        return driveRepository.closeExpiredOpenDrives(LocalDateTime.now());
    }

    private DepartmentBranch requireAuthoritativeStudentBranch(Student student) {
        DepartmentBranch authoritativeBranch = resolveAuthoritativeStudentBranch(student);
        if (authoritativeBranch == null) {
            throw new ForbiddenOperationException(
                    "Access denied: your student account does not have a valid department branch"
            );
        }
        return authoritativeBranch;
    }

    private boolean isStudentBranchInDrive(DepartmentBranch studentBranch, Set<String> eligibleBranches) {
        if (studentBranch == null || eligibleBranches == null || eligibleBranches.isEmpty()) {
            return false;
        }
        for (String allowed : eligibleBranches) {
            if (DepartmentBranch.fromCode(allowed).map(studentBranch::equals).orElse(false)) {
                return true;
            }
        }
        return false;
    }

    private Company requireEligibleCompany(Long companyId) {
        // Lock Company before reading detailed state so concurrent deleteCompany cannot bypass the drive-history guard.
        companyRepository.findByIdForUpdate(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Company not found with id: " + companyId));
        Company company = companyRepository.findDetailedById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Company not found with id: " + companyId));
        assertCompanyEligibleForDrive(company);
        return company;
    }

    private void assertCompanyEligibleForDrive(Company company) {
        if (company.getVerificationStatus() != CompanyVerificationStatus.VERIFIED) {
            throw new BadRequestException("Only verified companies are allowed to conduct placement drives");
        }
        if (company.getUser() == null || !company.getUser().isEnabled()) {
            throw new BadRequestException("Disabled company accounts are not allowed to conduct placement drives");
        }
    }

    private DepartmentBranch resolveAuthoritativeStudentBranch(Student student) {
        return DriveEligibilityCalculator.resolveAuthoritativeStudentBranch(student);
    }

    private PlacementDrive findDetailedDriveById(Long driveId) {
        return driveRepository.findDetailedById(driveId)
                .orElseThrow(() -> new ResourceNotFoundException("Placement drive not found with id: " + driveId));
    }

    private void validateDates(
            LocalDateTime openingDate,
            LocalDateTime closingDate,
            LocalDateTime now,
            boolean requireFutureClosing
    ) {
        if (!closingDate.isAfter(openingDate)) {
            throw new BadRequestException("Application closing date must be after application opening date");
        }
        if (requireFutureClosing && !closingDate.isAfter(now)) {
            throw new BadRequestException("Application closing date must be in the future");
        }
    }

    private void validateCompensation(PlacementDriveRequest request) {
        BigDecimal ctc = request.getCtcLpa();
        BigDecimal stipend = request.getStipendMonthly();
        boolean hasPositiveCtc = ctc != null && ctc.compareTo(BigDecimal.ZERO) > 0;
        boolean hasPositiveStipend = stipend != null && stipend.compareTo(BigDecimal.ZERO) > 0;
        boolean hasSalaryDetails = request.getSalaryDetails() != null && !request.getSalaryDetails().isBlank();

        switch (request.getEmploymentType()) {
            case FULL_TIME, PPO -> {
                if (!hasPositiveCtc) {
                    throw new BadRequestException("CTC (ctcLpa) greater than 0 is required for FULL_TIME and PPO drives");
                }
            }
            case INTERNSHIP -> {
                if (!hasPositiveStipend && !hasPositiveCtc) {
                    throw new BadRequestException("Monthly stipend or CTC greater than 0 is required for INTERNSHIP drives");
                }
            }
            case INTERNSHIP_PLUS_PPO, CONTRACT -> {
                if (!hasPositiveCtc && !hasPositiveStipend && !hasSalaryDetails) {
                    throw new BadRequestException("Compensation details (CTC, stipend, or salary breakdown) are required");
                }
            }
        }
    }

    private void validateStatusTransition(
            DriveStatus currentStatus,
            DriveStatus targetStatus,
            Company company,
            LocalDateTime closingDate,
            LocalDateTime now
    ) {
        if (currentStatus == targetStatus) {
            if (targetStatus == DriveStatus.OPEN) {
                assertCompanyEligibleForDrive(company);
                if (!closingDate.isAfter(now)) {
                    throw new BadRequestException("Cannot keep drive OPEN when application closing date is in the past");
                }
            }
            return;
        }

        if (currentStatus == DriveStatus.COMPLETED || currentStatus == DriveStatus.CANCELLED) {
            throw new BadRequestException("Cannot change status of a " + currentStatus + " placement drive");
        }

        if (targetStatus == DriveStatus.OPEN) {
            assertCompanyEligibleForDrive(company);
            if (!closingDate.isAfter(now)) {
                throw new BadRequestException("Cannot open placement drive when application closing date is in the past");
            }
        }
    }

    private void validateSort(Pageable pageable, Set<String> allowedProperties, String allowedList) {
        if (pageable == null || pageable.getSort().isUnsorted()) {
            return;
        }
        for (Sort.Order order : pageable.getSort()) {
            String property = order.getProperty();
            if (!allowedProperties.contains(property)) {
                throw new BadRequestException(
                        "Unsupported sort field '" + property + "'. Allowed fields: " + allowedList
                );
            }
        }
    }
}
