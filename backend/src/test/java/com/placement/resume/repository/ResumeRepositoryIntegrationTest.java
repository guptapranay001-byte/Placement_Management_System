package com.placement.resume.repository;

import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.resume.entity.Resume;
import com.placement.student.entity.Student;
import com.placement.student.repository.StudentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ResumeRepositoryIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private ResumeRepository resumeRepository;

    @Test
    void persistsVersionedResumesDeactivatesActiveAndQueriesOrderedHistory() {
        User user = new User();
        user.setFullName("Aryan Rao");
        user.setEmail("aryan.resume@college.edu");
        user.setPassword("hashed");
        user.setRole(UserRole.STUDENT);
        user.setEnabled(true);
        User savedUser = userRepository.save(user);

        Student student = new Student();
        student.setUser(savedUser);
        student.setCollegeName("JECRC University");
        student.setCourse("B.Tech");
        student.setBranch("CSE");
        student.setEnrollmentNumber("23BCON555");
        student.setCurrentSemester(7);
        student.setGraduationYear(2027);
        student.setCgpa(new BigDecimal("8.60"));
        student.setActiveBacklogs(0);
        Student savedStudent = studentRepository.save(student);

        Resume v1 = new Resume();
        v1.setStudent(savedStudent);
        v1.setOriginalFilename("aryan_v1.pdf");
        v1.setStorageFilename("uuid-v1.pdf");
        v1.setStorageKey("student-" + savedStudent.getId() + "/uuid-v1.pdf");
        v1.setFileSize(2048L);
        v1.setContentType(MediaType.APPLICATION_PDF_VALUE);
        v1.setVersionNumber(1);
        v1.setActive(true);
        resumeRepository.saveAndFlush(v1);

        assertThat(resumeRepository.findMaxVersionNumberByStudentId(savedStudent.getId())).isEqualTo(1);
        assertThat(resumeRepository.existsByStudentIdAndActiveTrue(savedStudent.getId())).isTrue();

        resumeRepository.deactivateActiveByStudentId(savedStudent.getId());

        Resume v2 = new Resume();
        v2.setStudent(savedStudent);
        v2.setOriginalFilename("aryan_v2.pdf");
        v2.setStorageFilename("uuid-v2.pdf");
        v2.setStorageKey("student-" + savedStudent.getId() + "/uuid-v2.pdf");
        v2.setFileSize(3072L);
        v2.setContentType(MediaType.APPLICATION_PDF_VALUE);
        v2.setVersionNumber(2);
        v2.setActive(true);
        resumeRepository.saveAndFlush(v2);

        Resume active = resumeRepository.findByStudentIdAndActiveTrue(savedStudent.getId()).orElseThrow();
        assertThat(active.getVersionNumber()).isEqualTo(2);

        List<Resume> history = resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(savedStudent.getId());
        assertThat(history).hasSize(2);
        assertThat(history.get(0).getVersionNumber()).isEqualTo(2);
        assertThat(history.get(1).isActive()).isFalse();
    }
}
