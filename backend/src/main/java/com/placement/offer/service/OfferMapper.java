package com.placement.offer.service;

import com.placement.application.entity.Application;
import com.placement.company.entity.Company;
import com.placement.offer.dto.OfferResponse;
import com.placement.offer.dto.OfferSummaryResponse;
import com.placement.offer.dto.UpdateOfferRequest;
import com.placement.offer.entity.Offer;
import com.placement.offer.entity.OfferStatus;
import com.placement.placement.entity.PlacementDrive;
import com.placement.student.entity.Student;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Maps between Offer DTOs and entities without exposing internal offer-letter storage paths or keys.
 */
@Component
public class OfferMapper {

    public void applyRequest(Offer offer, UpdateOfferRequest request) {
        offer.setJobTitle(request.getJobTitle().trim());
        offer.setEmploymentType(request.getEmploymentType());
        offer.setWorkLocation(request.getWorkLocation().trim());
        offer.setCtcLpa(request.getCtcLpa());
        offer.setBaseSalary(request.getBaseSalary());
        offer.setJoiningBonus(request.getJoiningBonus());
        offer.setPerformanceBonus(request.getPerformanceBonus());
        offer.setOtherCompensationDetails(blankToNull(request.getOtherCompensationDetails()));
        offer.setOfferReleaseDate(request.getOfferReleaseDate());
        offer.setOfferExpiryDate(request.getOfferExpiryDate());
        offer.setExpectedJoiningDate(request.getExpectedJoiningDate());
        offer.setRecruiterRemarks(blankToNull(request.getRecruiterRemarks()));
    }

    public OfferResponse toResponse(Offer offer, LocalDateTime referenceTime) {
        Application application = offer.getApplication();
        Student student = application.getStudent();
        PlacementDrive drive = application.getDrive();
        Company company = drive.getCompany();

        boolean letterAvailable = offer.getOfferLetterStorageKey() != null && !offer.getOfferLetterStorageKey().isBlank();
        OfferStatus resolvedStatus = offer.effectiveStatus(referenceTime);

        return OfferResponse.builder()
                .id(offer.getId())
                .applicationId(application.getId())
                .studentId(student.getId())
                .studentName(student.getUser().getFullName())
                .studentEmail(student.getUser().getEmail())
                .enrollmentNumber(student.getEnrollmentNumber())
                .studentPlacementStatus(student.getPlacementStatus())
                .driveId(drive.getId())
                .companyId(company.getId())
                .companyName(company.getCompanyName())
                .jobTitle(offer.getJobTitle())
                .employmentType(offer.getEmploymentType())
                .workLocation(offer.getWorkLocation())
                .ctcLpa(offer.getCtcLpa())
                .baseSalary(offer.getBaseSalary())
                .joiningBonus(offer.getJoiningBonus())
                .performanceBonus(offer.getPerformanceBonus())
                .otherCompensationDetails(offer.getOtherCompensationDetails())
                .offerReleaseDate(offer.getOfferReleaseDate())
                .offerExpiryDate(offer.getOfferExpiryDate())
                .expectedJoiningDate(offer.getExpectedJoiningDate())
                .status(resolvedStatus)
                .offerLetterAvailable(letterAvailable)
                .offerLetterOriginalFilename(letterAvailable ? offer.getOfferLetterOriginalFilename() : null)
                .offerLetterFileSize(letterAvailable ? offer.getOfferLetterFileSize() : null)
                .recruiterRemarks(offer.getRecruiterRemarks())
                .studentResponseRemarks(offer.getStudentResponseRemarks())
                .respondedAt(offer.getRespondedAt())
                .withdrawnAt(offer.getWithdrawnAt())
                .createdAt(offer.getCreatedAt())
                .updatedAt(offer.getUpdatedAt())
                .build();
    }

    public OfferSummaryResponse toSummaryResponse(Offer offer, LocalDateTime referenceTime) {
        Application application = offer.getApplication();
        Student student = application.getStudent();
        PlacementDrive drive = application.getDrive();
        Company company = drive.getCompany();
        boolean letterAvailable = offer.getOfferLetterStorageKey() != null && !offer.getOfferLetterStorageKey().isBlank();
        OfferStatus resolvedStatus = offer.effectiveStatus(referenceTime);

        return OfferSummaryResponse.builder()
                .id(offer.getId())
                .applicationId(application.getId())
                .studentId(student.getId())
                .studentName(student.getUser().getFullName())
                .studentEmail(student.getUser().getEmail())
                .enrollmentNumber(student.getEnrollmentNumber())
                .driveId(drive.getId())
                .companyId(company.getId())
                .companyName(company.getCompanyName())
                .jobTitle(offer.getJobTitle())
                .employmentType(offer.getEmploymentType())
                .workLocation(offer.getWorkLocation())
                .ctcLpa(offer.getCtcLpa())
                .offerReleaseDate(offer.getOfferReleaseDate())
                .offerExpiryDate(offer.getOfferExpiryDate())
                .expectedJoiningDate(offer.getExpectedJoiningDate())
                .status(resolvedStatus)
                .offerLetterAvailable(letterAvailable)
                .respondedAt(offer.getRespondedAt())
                .build();
    }

    private String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
