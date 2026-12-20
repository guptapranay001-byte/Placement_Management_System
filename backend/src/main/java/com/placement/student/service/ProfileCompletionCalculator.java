package com.placement.student.service;

import com.placement.student.dto.ProfileCompletionResponse;
import com.placement.student.entity.AcademicRecord;
import com.placement.student.entity.Student;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Computes weighted student profile completion metrics across all profile sections (total 100%).
 */
@Component
public class ProfileCompletionCalculator {

    private static final int PERSONAL_INFO_MAX = 25;
    private static final int ACADEMIC_DETAILS_MAX = 30;
    private static final int EDUCATION_DETAILS_MAX = 25;
    private static final int SKILLS_MAX = 10;
    private static final int CERTIFICATIONS_MAX = 10;

    public ProfileCompletionResponse calculate(Student student) {
        int personalScore = scorePersonalInfo(student);
        int academicScore = scoreAcademicDetails(student);
        int educationScore = scoreEducationDetails(student.getAcademicRecord());
        int skillsScore = (student.getSkills() != null && !student.getSkills().isEmpty()) ? SKILLS_MAX : 0;
        int certScore = (student.getCertifications() != null && !student.getCertifications().isEmpty())
                ? CERTIFICATIONS_MAX
                : 0;

        int total = personalScore + academicScore + educationScore + skillsScore + certScore;

        List<String> missingSections = new ArrayList<>();
        if (personalScore < PERSONAL_INFO_MAX) missingSections.add("PERSONAL_INFO");
        if (academicScore < ACADEMIC_DETAILS_MAX) missingSections.add("ACADEMIC_DETAILS");
        if (educationScore < EDUCATION_DETAILS_MAX) missingSections.add("EDUCATION_DETAILS");
        if (skillsScore < SKILLS_MAX) missingSections.add("SKILLS");
        if (certScore < CERTIFICATIONS_MAX) missingSections.add("CERTIFICATIONS");

        ProfileCompletionResponse.SectionCompletionDto sections = ProfileCompletionResponse.SectionCompletionDto.builder()
                .personalInfoScore(personalScore)
                .personalInfoMax(PERSONAL_INFO_MAX)
                .academicDetailsScore(academicScore)
                .academicDetailsMax(ACADEMIC_DETAILS_MAX)
                .educationDetailsScore(educationScore)
                .educationDetailsMax(EDUCATION_DETAILS_MAX)
                .skillsScore(skillsScore)
                .skillsMax(SKILLS_MAX)
                .certificationsScore(certScore)
                .certificationsMax(CERTIFICATIONS_MAX)
                .build();

        return ProfileCompletionResponse.builder()
                .completionPercentage(total)
                .complete(total == 100)
                .sections(sections)
                .missingSections(missingSections)
                .build();
    }

    private int scorePersonalInfo(Student student) {
        int score = 0;
        if (hasText(student.getPhone())) score += 5;
        if (student.getDateOfBirth() != null) score += 5;
        if (student.getGender() != null) score += 5;
        if (hasText(student.getAddress())
                && hasText(student.getCity())
                && hasText(student.getState())
                && hasText(student.getPincode())) {
            score += 5;
        }
        if (hasText(student.getLinkedinUrl())
                || hasText(student.getGithubUrl())
                || hasText(student.getPortfolioUrl())) {
            score += 5;
        }
        return score;
    }

    private int scoreAcademicDetails(Student student) {
        int score = 0;
        if (hasText(student.getCollegeName())) score += 5;
        if (hasText(student.getCourse())) score += 5;
        if (hasText(student.getBranch())) score += 5;
        if (hasText(student.getEnrollmentNumber())) score += 5;
        if (student.getCurrentSemester() != null && student.getGraduationYear() != null) score += 5;
        if (student.getCgpa() != null) score += 5;
        return score;
    }

    private int scoreEducationDetails(AcademicRecord record) {
        if (record == null) {
            return 0;
        }
        int score = 0;
        boolean tenthComplete = record.getTenthPercentage() != null
                && hasText(record.getTenthBoard())
                && record.getTenthPassingYear() != null;
        if (tenthComplete) {
            score += 12;
        }

        boolean twelfthComplete = record.getTwelfthPercentage() != null
                && hasText(record.getTwelfthBoard())
                && record.getTwelfthPassingYear() != null;
        boolean diplomaComplete = record.getDiplomaPercentage() != null
                && hasText(record.getDiplomaInstitution())
                && record.getDiplomaPassingYear() != null;
        if (twelfthComplete || diplomaComplete) {
            score += 13;
        }
        return score;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
