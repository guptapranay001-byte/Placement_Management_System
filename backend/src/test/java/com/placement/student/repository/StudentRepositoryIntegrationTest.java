package com.placement.student.repository;

import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.student.entity.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class StudentRepositoryIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StudentRepository studentRepository;

    @Test
    void persistsStudentWithAcademicRecordSkillsCertificationsAndFiltersViaSpecification() {
        User user = new User();
        user.setFullName("Kabir Singh");
        user.setEmail("kabir@college.edu");
        user.setPassword("hashed-password");
        user.setRole(UserRole.STUDENT);
        user.setEnabled(true);
        User savedUser = userRepository.save(user);

        Student student = new Student();
        student.setUser(savedUser);
        student.setPhone("+91 9998887776");
        student.setGender(Gender.MALE);
        student.setCollegeName("JECRC University");
        student.setCourse("B.Tech");
        student.setBranch("CSE");
        student.setEnrollmentNumber("23BCON777");
        student.setCurrentSemester(7);
        student.setGraduationYear(2027);
        student.setCgpa(new BigDecimal("8.85"));
        student.setActiveBacklogs(0);
        student.setTotalBacklogs(0);
        student.setVerificationStatus(VerificationStatus.VERIFIED);
        student.setPlacementStatus(PlacementStatus.UNPLACED);
        student.setProfileCompletionPercentage(90);
        student.setSkills(Set.of("Java", "MySQL"));
        student.setCertifications(List.of(
                new StudentCertification("Oracle Java 21", "Oracle", LocalDate.of(2025, 3, 1), null, "OCPJ-21", null)
        ));

        AcademicRecord record = new AcademicRecord();
        record.setTenthBoard("CBSE");
        record.setTenthPassingYear(2021);
        record.setTenthPercentage(new BigDecimal("94.00"));
        student.attachAcademicRecord(record);

        Student savedStudent = studentRepository.saveAndFlush(student);

        Student fetched = studentRepository.findDetailedByUserId(savedUser.getId()).orElseThrow();
        assertThat(fetched.getId()).isEqualTo(savedStudent.getId());
        assertThat(fetched.getAcademicRecord().getTenthPercentage()).isEqualByComparingTo("94.00");
        assertThat(fetched.getSkills()).containsExactlyInAnyOrder("Java", "MySQL");
        assertThat(fetched.getCertifications()).hasSize(1);
        assertThat(studentRepository.existsByEnrollmentNumberIgnoreCase("23bcon777")).isTrue();

        Page<Student> filtered = studentRepository.findAll(
                StudentSpecifications.filterBy(
                        "cse",
                        2027,
                        new BigDecimal("8.50"),
                        0,
                        VerificationStatus.VERIFIED,
                        PlacementStatus.UNPLACED,
                        "kabir"
                ),
                PageRequest.of(0, 10)
        );
        assertThat(filtered.getTotalElements()).isEqualTo(1);
        assertThat(filtered.getContent().get(0).getUser().getEmail()).isEqualTo("kabir@college.edu");
    }

    @Test
    void findUnprofiledStudentUsers_excludesDisabledAndProfiledUsers() {
        User enabledUnprofiled = new User();
        enabledUnprofiled.setFullName("Active Unprofiled");
        enabledUnprofiled.setEmail("active.unprofiled.it27@jecrc.ac.in");
        enabledUnprofiled.setPassword("hashed-password");
        enabledUnprofiled.setRole(UserRole.STUDENT);
        enabledUnprofiled.setBranch(com.placement.auth.entity.DepartmentBranch.IT);
        enabledUnprofiled.setEnabled(true);
        userRepository.save(enabledUnprofiled);

        User disabledUnprofiled = new User();
        disabledUnprofiled.setFullName("Disabled Unprofiled");
        disabledUnprofiled.setEmail("disabled.unprofiled.it27@jecrc.ac.in");
        disabledUnprofiled.setPassword("hashed-password");
        disabledUnprofiled.setRole(UserRole.STUDENT);
        disabledUnprofiled.setBranch(com.placement.auth.entity.DepartmentBranch.IT);
        disabledUnprofiled.setEnabled(false);
        userRepository.saveAndFlush(disabledUnprofiled);

        Page<User> result = studentRepository.findUnprofiledStudentUsers(
                com.placement.auth.entity.DepartmentBranch.IT,
                null,
                PageRequest.of(0, 10)
        );

        assertThat(result.getContent())
                .extracting(User::getEmail)
                .containsExactly("active.unprofiled.it27@jecrc.ac.in");
    }
}
