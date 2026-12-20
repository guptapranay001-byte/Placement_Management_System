package com.placement.placement.service;

import com.placement.common.exception.BadRequestException;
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
import com.placement.student.entity.Student;
import com.placement.student.repository.StudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Business logic for creating, moderating, browsing, and evaluating eligibility for placement drives.
 */
@Service
@RequiredArgsConstructor
public class PlacementDriveService {

    private final PlacementDriveRepository driveRepository;
    private final CompanyRepository companyRepository;
    private final StudentRepository studentRepository;
    private final PlacementDriveMapper driveMapper;
    private final DriveEligibilityCalculator eligibilityCalculator;

    @Transactional
    public PlacementDriveResponse createDrive(PlacementDriveRequest request) {
        LocalDateTime now = LocalDateTime.now();
        Company company = requireVerifiedCompany(request.getCompanyId());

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
        LocalDateTime now = LocalDateTime.now();
        Specification<PlacementDrive> spec = PlacementDriveSpecifications.filterForAdmin(
                companyId, status, workMode, employmentType, branch, graduationYear, minCtcLpa, search
        );
        Page<PlacementDriveSummaryResponse> page = driveRepository.findAll(spec, pageable)
                .map(drive -> driveMapper.toSummaryResponse(drive, now));
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public PlacementDriveResponse getDriveById(Long driveId) {
        PlacementDrive drive = findDetailedDriveById(driveId);
        return driveMapper.toResponse(drive, LocalDateTime.now());
    }

    @Transactional
    public PlacementDriveResponse updateDrive(Long driveId, PlacementDriveRequest request) {
        LocalDateTime now = LocalDateTime.now();
        PlacementDrive drive = findDetailedDriveById(driveId);
        if (drive.getStatus() == DriveStatus.COMPLETED || drive.getStatus() == DriveStatus.CANCELLED) {
            throw new BadRequestException("Completed or cancelled placement drives cannot be updated");
        }

        Company company = requireVerifiedCompany(request.getCompanyId());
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
        PlacementDrive drive = driveRepository.findById(driveId)
                .orElseThrow(() -> new ResourceNotFoundException("Placement drive not found with id: " + driveId));
        driveRepository.delete(drive);
    }

    @Transactional(readOnly = true)
    public PagedResponse<PlacementDriveSummaryResponse> listOpenDrivesForStudent(
            WorkMode workMode,
            EmploymentType employmentType,
            String branch,
            Integer graduationYear,
            String search,
            Pageable pageable
    ) {
        LocalDateTime now = LocalDateTime.now();
        Specification<PlacementDrive> spec = PlacementDriveSpecifications.filterOpenForStudents(
                now, workMode, employmentType, branch, graduationYear, search
        );
        Page<PlacementDriveSummaryResponse> page = driveRepository.findAll(spec, pageable)
                .map(drive -> driveMapper.toSummaryResponse(drive, now));
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public DriveEligibilityResponse checkEligibility(Long userId, Long driveId) {
        PlacementDrive drive = findDetailedDriveById(driveId);
        if (drive.getStatus() == DriveStatus.DRAFT || drive.getStatus() == DriveStatus.CANCELLED) {
            throw new ForbiddenOperationException("This placement drive is not available to students");
        }

        Student student = studentRepository.findDetailedByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Student profile not found. Please complete your student profile before checking eligibility"
                ));

        return eligibilityCalculator.evaluate(student, drive, LocalDateTime.now());
    }

    private Company requireVerifiedCompany(Long companyId) {
        Company company = companyRepository.findDetailedById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Company not found with id: " + companyId));
        if (company.getVerificationStatus() != CompanyVerificationStatus.VERIFIED) {
            throw new BadRequestException("Only verified companies are allowed to conduct placement drives");
        }
        return company;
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
            if (targetStatus == DriveStatus.OPEN && !closingDate.isAfter(now)) {
                throw new BadRequestException("Cannot keep drive OPEN when application closing date is in the past");
            }
            return;
        }

        if (currentStatus == DriveStatus.COMPLETED || currentStatus == DriveStatus.CANCELLED) {
            throw new BadRequestException("Cannot change status of a " + currentStatus + " placement drive");
        }

        if (targetStatus == DriveStatus.OPEN) {
            if (company.getVerificationStatus() != CompanyVerificationStatus.VERIFIED) {
                throw new BadRequestException("Cannot open placement drive for an unverified company");
            }
            if (!closingDate.isAfter(now)) {
                throw new BadRequestException("Cannot open placement drive when application closing date is in the past");
            }
        }
    }
}
