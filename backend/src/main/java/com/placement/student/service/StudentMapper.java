package com.placement.student.service;

import com.placement.auth.entity.User;
import com.placement.common.exception.BadRequestException;
import com.placement.student.dto.*;
import com.placement.student.entity.AcademicRecord;
import com.placement.student.entity.Student;
import com.placement.student.entity.StudentCertification;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Handles bidirectional mapping and input normalization between student DTOs and JPA entities.
 */
@Component
@RequiredArgsConstructor
public class StudentMapper {

    private final ProfileCompletionCalculator completionCalculator;

    public void applyProfileRequest(Student student, StudentProfileRequest request) {
        applyPersonalInfo(student, request.getPersonalInfo());
        applyAcademicDetails(student, request.getAcademicDetails());
        applyEducationDetails(student, request.getEducationDetails());

        if (request.getSkills() != null) {
            student.setSkills(normalizeSkills(request.getSkills()));
        }
        if (request.getCertifications() != null) {
            student.setCertifications(mapCertifications(request.getCertifications()));
        }
    }

    public Set<String> normalizeSkills(List<String> rawSkills) {
        Set<String> normalized = new LinkedHashSet<>();
        Set<String> seenLower = new HashSet<>();
        if (rawSkills == null) {
            return normalized;
        }
        for (String skill : rawSkills) {
            if (skill == null || skill.isBlank()) {
                continue;
            }
            String trimmed = skill.trim();
            if (seenLower.add(trimmed.toLowerCase(Locale.ROOT))) {
                normalized.add(trimmed);
            }
        }
        return normalized;
    }

    public List<StudentCertification> mapCertifications(List<CertificationDto> dtoList) {
        List<StudentCertification> result = new ArrayList<>();
        if (dtoList == null) {
            return result;
        }
        for (CertificationDto dto : dtoList) {
            if (dto.getIssueDate() != null
                    && dto.getExpiryDate() != null
                    && dto.getExpiryDate().isBefore(dto.getIssueDate())) {
                throw new BadRequestException("Certification expiry date cannot be before issue date");
            }
            result.add(new StudentCertification(
                    dto.getTitle().trim(),
                    dto.getIssuingOrganization().trim(),
                    dto.getIssueDate(),
                    dto.getExpiryDate(),
                    blankToNull(dto.getCredentialId()),
                    blankToNull(dto.getCredentialUrl())
            ));
        }
        return result;
    }

    public StudentProfileResponse toProfileResponse(Student student) {
        User user = student.getUser();
        ProfileCompletionResponse completion = completionCalculator.calculate(student);

        return StudentProfileResponse.builder()
                .id(student.getId())
                .userId(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .personalInfo(toPersonalInfoDto(student))
                .academicDetails(toAcademicDetailsDto(student))
                .educationDetails(toEducationDetailsDto(student.getAcademicRecord()))
                .skills(new ArrayList<>(student.getSkills()))
                .certifications(toCertificationDtos(student.getCertifications()))
                .verificationStatus(student.getVerificationStatus())
                .placementStatus(student.getPlacementStatus())
                .verificationRemarks(student.getVerificationRemarks())
                .profileCompletion(completion)
                .createdAt(student.getCreatedAt())
                .updatedAt(student.getUpdatedAt())
                .build();
    }

    public StudentSummaryResponse toSummaryResponse(Student student) {
        User user = student.getUser();
        return StudentSummaryResponse.builder()
                .id(student.getId())
                .userId(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .enrollmentNumber(student.getEnrollmentNumber())
                .collegeName(student.getCollegeName())
                .course(student.getCourse())
                .branch(student.getBranch())
                .currentSemester(student.getCurrentSemester())
                .graduationYear(student.getGraduationYear())
                .cgpa(student.getCgpa())
                .activeBacklogs(student.getActiveBacklogs())
                .verificationStatus(student.getVerificationStatus())
                .placementStatus(student.getPlacementStatus())
                .profileCompletionPercentage(student.getProfileCompletionPercentage())
                .updatedAt(student.getUpdatedAt())
                .build();
    }

    private void applyPersonalInfo(Student student, PersonalInfoDto dto) {
        if (dto == null) {
            return;
        }
        student.setPhone(blankToNull(dto.getPhone()));
        student.setAlternatePhone(blankToNull(dto.getAlternatePhone()));
        student.setDateOfBirth(dto.getDateOfBirth());
        student.setGender(dto.getGender());
        student.setAddress(blankToNull(dto.getAddress()));
        student.setCity(blankToNull(dto.getCity()));
        student.setState(blankToNull(dto.getState()));
        student.setPincode(blankToNull(dto.getPincode()));
        student.setLinkedinUrl(blankToNull(dto.getLinkedinUrl()));
        student.setGithubUrl(blankToNull(dto.getGithubUrl()));
        student.setPortfolioUrl(blankToNull(dto.getPortfolioUrl()));
        student.setBio(blankToNull(dto.getBio()));
    }

    private void applyAcademicDetails(Student student, AcademicDetailsDto dto) {
        int activeBacklogs = dto.getActiveBacklogs();
        int totalBacklogs = dto.getTotalBacklogs() != null ? dto.getTotalBacklogs() : activeBacklogs;
        if (totalBacklogs < activeBacklogs) {
            throw new BadRequestException("Total backlogs cannot be less than active backlogs");
        }

        student.setCollegeName(dto.getCollegeName().trim());
        student.setCourse(dto.getCourse().trim());
        student.setBranch(blankToNull(dto.getBranch()));
        student.setEnrollmentNumber(dto.getEnrollmentNumber().trim().toUpperCase(Locale.ROOT));
        student.setCurrentSemester(dto.getCurrentSemester());
        student.setGraduationYear(dto.getGraduationYear());
        student.setCgpa(dto.getCgpa());
        student.setActiveBacklogs(activeBacklogs);
        student.setTotalBacklogs(totalBacklogs);
    }

    private void applyEducationDetails(Student student, EducationDetailsDto dto) {
        if (dto == null) {
            return;
        }
        AcademicRecord record = student.getAcademicRecord();
        if (record == null) {
            record = new AcademicRecord();
            student.attachAcademicRecord(record);
        }
        record.setTenthSchool(blankToNull(dto.getTenthSchool()));
        record.setTenthBoard(blankToNull(dto.getTenthBoard()));
        record.setTenthPassingYear(dto.getTenthPassingYear());
        record.setTenthPercentage(dto.getTenthPercentage());
        record.setTwelfthSchool(blankToNull(dto.getTwelfthSchool()));
        record.setTwelfthBoard(blankToNull(dto.getTwelfthBoard()));
        record.setTwelfthPassingYear(dto.getTwelfthPassingYear());
        record.setTwelfthPercentage(dto.getTwelfthPercentage());
        record.setDiplomaInstitution(blankToNull(dto.getDiplomaInstitution()));
        record.setDiplomaBranch(blankToNull(dto.getDiplomaBranch()));
        record.setDiplomaPassingYear(dto.getDiplomaPassingYear());
        record.setDiplomaPercentage(dto.getDiplomaPercentage());
        record.setTotalCredits(dto.getTotalCredits());
        record.setGapYears(dto.getGapYears() != null ? dto.getGapYears() : 0);
        record.setAchievements(blankToNull(dto.getAchievements()));
    }

    private PersonalInfoDto toPersonalInfoDto(Student student) {
        PersonalInfoDto dto = new PersonalInfoDto();
        dto.setPhone(student.getPhone());
        dto.setAlternatePhone(student.getAlternatePhone());
        dto.setDateOfBirth(student.getDateOfBirth());
        dto.setGender(student.getGender());
        dto.setAddress(student.getAddress());
        dto.setCity(student.getCity());
        dto.setState(student.getState());
        dto.setPincode(student.getPincode());
        dto.setLinkedinUrl(student.getLinkedinUrl());
        dto.setGithubUrl(student.getGithubUrl());
        dto.setPortfolioUrl(student.getPortfolioUrl());
        dto.setBio(student.getBio());
        return dto;
    }

    private AcademicDetailsDto toAcademicDetailsDto(Student student) {
        AcademicDetailsDto dto = new AcademicDetailsDto();
        dto.setCollegeName(student.getCollegeName());
        dto.setCourse(student.getCourse());
        dto.setBranch(student.getBranch());
        dto.setEnrollmentNumber(student.getEnrollmentNumber());
        dto.setCurrentSemester(student.getCurrentSemester());
        dto.setGraduationYear(student.getGraduationYear());
        dto.setCgpa(student.getCgpa());
        dto.setActiveBacklogs(student.getActiveBacklogs());
        dto.setTotalBacklogs(student.getTotalBacklogs());
        return dto;
    }

    private EducationDetailsDto toEducationDetailsDto(AcademicRecord record) {
        if (record == null) {
            return null;
        }
        EducationDetailsDto dto = new EducationDetailsDto();
        dto.setTenthSchool(record.getTenthSchool());
        dto.setTenthBoard(record.getTenthBoard());
        dto.setTenthPassingYear(record.getTenthPassingYear());
        dto.setTenthPercentage(record.getTenthPercentage());
        dto.setTwelfthSchool(record.getTwelfthSchool());
        dto.setTwelfthBoard(record.getTwelfthBoard());
        dto.setTwelfthPassingYear(record.getTwelfthPassingYear());
        dto.setTwelfthPercentage(record.getTwelfthPercentage());
        dto.setDiplomaInstitution(record.getDiplomaInstitution());
        dto.setDiplomaBranch(record.getDiplomaBranch());
        dto.setDiplomaPassingYear(record.getDiplomaPassingYear());
        dto.setDiplomaPercentage(record.getDiplomaPercentage());
        dto.setTotalCredits(record.getTotalCredits());
        dto.setGapYears(record.getGapYears());
        dto.setAchievements(record.getAchievements());
        return dto;
    }

    private List<CertificationDto> toCertificationDtos(List<StudentCertification> entities) {
        List<CertificationDto> list = new ArrayList<>();
        if (entities == null) {
            return list;
        }
        for (StudentCertification entity : entities) {
            CertificationDto dto = new CertificationDto();
            dto.setTitle(entity.getTitle());
            dto.setIssuingOrganization(entity.getIssuingOrganization());
            dto.setIssueDate(entity.getIssueDate());
            dto.setExpiryDate(entity.getExpiryDate());
            dto.setCredentialId(entity.getCredentialId());
            dto.setCredentialUrl(entity.getCredentialUrl());
            list.add(dto);
        }
        return list;
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
