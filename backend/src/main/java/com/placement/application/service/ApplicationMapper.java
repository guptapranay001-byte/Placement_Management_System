package com.placement.application.service;

import com.placement.application.dto.ApplicationResponse;
import com.placement.application.dto.ApplicationSummaryResponse;
import com.placement.application.entity.Application;
import com.placement.company.entity.Company;
import com.placement.placement.entity.PlacementDrive;
import com.placement.resume.entity.Resume;
import com.placement.student.entity.Student;
import org.springframework.stereotype.Component;

/**
 * Maps {@link Application} entities into public-safe detailed and summary DTOs without exposing
 * internal resume storage filenames or storage keys.
 */
@Component
public class ApplicationMapper {

    public ApplicationResponse toResponse(Application application, boolean includeInternalRemarks) {
        Student student = application.getStudent();
        PlacementDrive drive = application.getDrive();
        Company company = drive.getCompany();
        Resume resume = application.getResume();

        return ApplicationResponse.builder()
                .id(application.getId())
                .studentId(student.getId())
                .studentName(student.getUser().getFullName())
                .studentEmail(student.getUser().getEmail())
                .enrollmentNumber(student.getEnrollmentNumber())
                .collegeName(student.getCollegeName())
                .course(student.getCourse())
                .branch(student.getBranch())
                .currentSemester(student.getCurrentSemester())
                .graduationYear(student.getGraduationYear())
                .cgpa(student.getCgpa())
                .activeBacklogs(student.getActiveBacklogs())
                .driveId(drive.getId())
                .companyId(company.getId())
                .companyName(company.getCompanyName())
                .jobTitle(drive.getJobTitle())
                .jobLocation(drive.getJobLocation())
                .workMode(drive.getWorkMode())
                .employmentType(drive.getEmploymentType())
                .driveStatus(drive.getStatus())
                .status(application.getStatus())
                .appliedAt(application.getAppliedAt())
                .updatedAt(application.getUpdatedAt())
                .withdrawnAt(application.getWithdrawnAt())
                .resumeAvailable(resume != null)
                .resumeId(resume != null ? resume.getId() : null)
                .resumeOriginalFilename(resume != null ? resume.getOriginalFilename() : null)
                .resumeVersionNumber(resume != null ? resume.getVersionNumber() : null)
                .remarks(includeInternalRemarks ? application.getRemarks() : null)
                .rejectionReason(application.getRejectionReason())
                .build();
    }

    public ApplicationSummaryResponse toSummaryResponse(Application application, boolean includeInternalRemarks) {
        Student student = application.getStudent();
        PlacementDrive drive = application.getDrive();
        Company company = drive.getCompany();
        Resume resume = application.getResume();

        return ApplicationSummaryResponse.builder()
                .id(application.getId())
                .studentId(student.getId())
                .studentName(student.getUser().getFullName())
                .studentEmail(student.getUser().getEmail())
                .enrollmentNumber(student.getEnrollmentNumber())
                .branch(student.getBranch())
                .graduationYear(student.getGraduationYear())
                .cgpa(student.getCgpa())
                .activeBacklogs(student.getActiveBacklogs())
                .driveId(drive.getId())
                .companyId(company.getId())
                .companyName(company.getCompanyName())
                .jobTitle(drive.getJobTitle())
                .status(application.getStatus())
                .appliedAt(application.getAppliedAt())
                .updatedAt(application.getUpdatedAt())
                .withdrawnAt(application.getWithdrawnAt())
                .resumeAvailable(resume != null)
                .resumeId(resume != null ? resume.getId() : null)
                .resumeOriginalFilename(resume != null ? resume.getOriginalFilename() : null)
                .remarks(includeInternalRemarks ? application.getRemarks() : null)
                .rejectionReason(application.getRejectionReason())
                .build();
    }
}
