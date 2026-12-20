package com.placement.student.service;

import com.placement.student.dto.ProfileCompletionResponse;
import com.placement.student.entity.AcademicRecord;
import com.placement.student.entity.Gender;
import com.placement.student.entity.Student;
import com.placement.student.entity.StudentCertification;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ProfileCompletionCalculatorTest {

    private final ProfileCompletionCalculator calculator = new ProfileCompletionCalculator();

    @Test
    void calculate_scoresOnlyProvidedAcademicFieldsWhenProfileMinimal() {
        Student student = new Student();
        student.setCollegeName("JECRC University");
        student.setCourse("B.Tech");
        student.setBranch("CSE");
        student.setEnrollmentNumber("23BCON001");
        student.setCurrentSemester(7);
        student.setGraduationYear(2027);
        student.setCgpa(new BigDecimal("8.75"));

        ProfileCompletionResponse result = calculator.calculate(student);

        assertThat(result.getCompletionPercentage()).isEqualTo(30);
        assertThat(result.isComplete()).isFalse();
        assertThat(result.getMissingSections())
                .containsExactly("PERSONAL_INFO", "EDUCATION_DETAILS", "SKILLS", "CERTIFICATIONS");
    }

    @Test
    void calculate_returns100WhenAllSectionsCompleteWithTwelfth() {
        Student student = buildCompleteStudent();

        ProfileCompletionResponse result = calculator.calculate(student);

        assertThat(result.getCompletionPercentage()).isEqualTo(100);
        assertThat(result.isComplete()).isTrue();
        assertThat(result.getMissingSections()).isEmpty();
    }

    @Test
    void calculate_acceptsDiplomaInsteadOfTwelfthForFullEducationScore() {
        Student student = buildCompleteStudent();
        AcademicRecord record = student.getAcademicRecord();
        record.setTwelfthBoard(null);
        record.setTwelfthPassingYear(null);
        record.setTwelfthPercentage(null);
        record.setDiplomaInstitution("Government Polytechnic");
        record.setDiplomaPassingYear(2024);
        record.setDiplomaPercentage(new BigDecimal("88.50"));

        ProfileCompletionResponse result = calculator.calculate(student);

        assertThat(result.getSections().getEducationDetailsScore()).isEqualTo(25);
        assertThat(result.getCompletionPercentage()).isEqualTo(100);
    }

    private Student buildCompleteStudent() {
        Student student = new Student();
        student.setPhone("+91 9876543210");
        student.setDateOfBirth(LocalDate.of(2005, 4, 15));
        student.setGender(Gender.FEMALE);
        student.setAddress("123 Campus Road");
        student.setCity("Jaipur");
        student.setState("Rajasthan");
        student.setPincode("302022");
        student.setLinkedinUrl("https://linkedin.com/in/student");

        student.setCollegeName("JECRC University");
        student.setCourse("B.Tech");
        student.setBranch("CSE");
        student.setEnrollmentNumber("23BCON101");
        student.setCurrentSemester(7);
        student.setGraduationYear(2027);
        student.setCgpa(new BigDecimal("9.10"));

        AcademicRecord record = new AcademicRecord();
        record.setTenthBoard("CBSE");
        record.setTenthPassingYear(2021);
        record.setTenthPercentage(new BigDecimal("93.40"));
        record.setTwelfthBoard("CBSE");
        record.setTwelfthPassingYear(2023);
        record.setTwelfthPercentage(new BigDecimal("91.20"));
        student.attachAcademicRecord(record);

        student.setSkills(Set.of("Java", "Spring Boot", "MySQL"));
        student.setCertifications(List.of(
                new StudentCertification("AWS Cloud Practitioner", "AWS", LocalDate.of(2025, 1, 10), null, "AWS-123", null)
        ));
        return student;
    }
}
