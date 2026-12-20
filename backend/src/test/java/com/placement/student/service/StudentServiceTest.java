package com.placement.student.service;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.service.UserAccountLookupService;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.student.dto.*;
import com.placement.student.entity.*;
import com.placement.student.repository.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StudentServiceTest {

    @Mock
    private StudentRepository studentRepository;

    @Mock
    private UserAccountLookupService userAccountLookupService;

    private ProfileCompletionCalculator completionCalculator;
    private StudentMapper studentMapper;
    private StudentService studentService;
    private User studentUser;

    @BeforeEach
    void setUp() {
        completionCalculator = new ProfileCompletionCalculator();
        studentMapper = new StudentMapper(completionCalculator);
        studentService = new StudentService(
                studentRepository, userAccountLookupService, completionCalculator, studentMapper
        );

        studentUser = new User();
        studentUser.setId(11L);
        studentUser.setFullName("Neha Sharma");
        studentUser.setEmail("neha@college.edu");
        studentUser.setRole(UserRole.STUDENT);
        studentUser.setEnabled(true);
    }

    @Test
    void createOwnProfile_normalizesEnrollmentDeduplicatesSkillsAndCalculatesCompletion() {
        StudentProfileRequest request = buildValidProfileRequest();
        request.getAcademicDetails().setEnrollmentNumber("  23bcon009 ");
        request.setSkills(List.of("Java", "java", " Spring Boot ", "  "));

        when(userAccountLookupService.getRequiredUser(11L)).thenReturn(studentUser);
        when(studentRepository.existsByUserId(11L)).thenReturn(false);
        when(studentRepository.existsByEnrollmentNumberIgnoreCase("23BCON009")).thenReturn(false);
        when(studentRepository.save(any(Student.class))).thenAnswer(inv -> {
            Student s = inv.getArgument(0);
            s.setId(101L);
            return s;
        });

        StudentProfileResponse response = studentService.createOwnProfile(11L, request);

        ArgumentCaptor<Student> captor = ArgumentCaptor.forClass(Student.class);
        verify(studentRepository).save(captor.capture());

        Student saved = captor.getValue();
        assertThat(saved.getEnrollmentNumber()).isEqualTo("23BCON009");
        assertThat(saved.getSkills()).containsExactly("Java", "Spring Boot");
        assertThat(saved.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);
        assertThat(saved.getPlacementStatus()).isEqualTo(PlacementStatus.UNPLACED);
        assertThat(response.getProfileCompletion().getCompletionPercentage()).isEqualTo(100);
        assertThat(response.getId()).isEqualTo(101L);
    }

    @Test
    void createOwnProfile_rejectsNonStudentUser() {
        studentUser.setRole(UserRole.COMPANY);
        when(userAccountLookupService.getRequiredUser(11L)).thenReturn(studentUser);

        assertThatThrownBy(() -> studentService.createOwnProfile(11L, buildValidProfileRequest()))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void createOwnProfile_rejectsDuplicateStudentProfileOrEnrollment() {
        when(userAccountLookupService.getRequiredUser(11L)).thenReturn(studentUser);
        when(studentRepository.existsByUserId(11L)).thenReturn(true);

        assertThatThrownBy(() -> studentService.createOwnProfile(11L, buildValidProfileRequest()))
                .isInstanceOf(DuplicateResourceException.class);

        when(studentRepository.existsByUserId(11L)).thenReturn(false);
        when(studentRepository.existsByEnrollmentNumberIgnoreCase("23BCON009")).thenReturn(true);

        assertThatThrownBy(() -> studentService.createOwnProfile(11L, buildValidProfileRequest()))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void createOwnProfile_rejectsTotalBacklogsLessThanActiveBacklogs() {
        StudentProfileRequest request = buildValidProfileRequest();
        request.getAcademicDetails().setActiveBacklogs(2);
        request.getAcademicDetails().setTotalBacklogs(1);

        when(userAccountLookupService.getRequiredUser(11L)).thenReturn(studentUser);
        when(studentRepository.existsByUserId(11L)).thenReturn(false);
        when(studentRepository.existsByEnrollmentNumberIgnoreCase("23BCON009")).thenReturn(false);

        assertThatThrownBy(() -> studentService.createOwnProfile(11L, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Total backlogs");
    }

    @Test
    void updateOwnProfile_resetsVerificationWhenProtectedAcademicFieldsChange() {
        Student existing = new Student();
        existing.setId(55L);
        existing.setUser(studentUser);
        existing.setVerificationStatus(VerificationStatus.VERIFIED);
        existing.setPlacementStatus(PlacementStatus.UNPLACED);
        studentMapper.applyProfileRequest(existing, buildValidProfileRequest());

        StudentProfileRequest updateRequest = buildValidProfileRequest();
        updateRequest.getAcademicDetails().setCgpa(new BigDecimal("9.50"));

        when(studentRepository.findDetailedByUserId(11L)).thenReturn(Optional.of(existing));
        when(studentRepository.existsByEnrollmentNumberIgnoreCaseAndIdNot("23BCON009", 55L)).thenReturn(false);
        when(studentRepository.save(any(Student.class))).thenAnswer(inv -> inv.getArgument(0));

        StudentProfileResponse response = studentService.updateOwnProfile(11L, updateRequest);

        assertThat(response.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);
        assertThat(response.getVerificationRemarks()).contains("re-verification");
    }

    @Test
    void updateOwnProfile_preservesVerificationWhenOnlyPersonalInfoChanges() {
        Student existing = new Student();
        existing.setId(55L);
        existing.setUser(studentUser);
        existing.setVerificationStatus(VerificationStatus.VERIFIED);
        existing.setPlacementStatus(PlacementStatus.UNPLACED);
        studentMapper.applyProfileRequest(existing, buildValidProfileRequest());

        StudentProfileRequest updateRequest = buildValidProfileRequest();
        updateRequest.getPersonalInfo().setBio("Backend developer interested in distributed systems.");

        when(studentRepository.findDetailedByUserId(11L)).thenReturn(Optional.of(existing));
        when(studentRepository.existsByEnrollmentNumberIgnoreCaseAndIdNot("23BCON009", 55L)).thenReturn(false);
        when(studentRepository.save(any(Student.class))).thenAnswer(inv -> inv.getArgument(0));

        StudentProfileResponse response = studentService.updateOwnProfile(11L, updateRequest);

        assertThat(response.getVerificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
    }

    @Test
    void updateVerificationStatus_requiresRemarksWhenRejected() {
        Student existing = new Student();
        existing.setId(55L);
        existing.setUser(studentUser);
        when(studentRepository.findDetailedById(55L)).thenReturn(Optional.of(existing));

        StudentVerificationRequest rejectWithoutRemarks = new StudentVerificationRequest();
        rejectWithoutRemarks.setVerificationStatus(VerificationStatus.REJECTED);
        rejectWithoutRemarks.setVerificationRemarks("   ");

        assertThatThrownBy(() -> studentService.updateVerificationStatus(55L, rejectWithoutRemarks))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("remarks");
    }

    @Test
    void createProfileByAdmin_rejectsNonStudentTargetUser() {
        User companyUser = new User();
        companyUser.setId(99L);
        companyUser.setRole(UserRole.COMPANY);

        AdminCreateStudentRequest adminReq = new AdminCreateStudentRequest();
        adminReq.setUserId(99L);
        adminReq.setAcademicDetails(buildValidProfileRequest().getAcademicDetails());

        when(userAccountLookupService.getRequiredUser(99L)).thenReturn(companyUser);

        assertThatThrownBy(() -> studentService.createProfileByAdmin(adminReq))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void deleteStudent_throwsWhenNotFound() {
        when(studentRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> studentService.deleteStudent(404L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void createAndUpdateProfile_silentlyOverwriteSpoofedOrBlankBranchFromAuthoritativeUserBranch() {
        studentUser.setEmail("pranay.gupta.it27@jecrc.ac.in");
        studentUser.setInstitution(Institution.JECRC_FOUNDATION);
        studentUser.setBranch(DepartmentBranch.IT);

        StudentProfileRequest createReq = buildValidProfileRequest();
        createReq.getAcademicDetails().setBranch("CSE");

        when(userAccountLookupService.getRequiredUser(11L)).thenReturn(studentUser);
        when(studentRepository.existsByUserId(11L)).thenReturn(false);
        when(studentRepository.existsByEnrollmentNumberIgnoreCase("23BCON009")).thenReturn(false);
        when(studentRepository.save(any(Student.class))).thenAnswer(inv -> {
            Student s = inv.getArgument(0);
            s.setId(102L);
            return s;
        });

        StudentProfileResponse created = studentService.createOwnProfile(11L, createReq);
        assertThat(created.getAcademicDetails().getCollegeName()).isEqualTo("JECRC Foundation");
        assertThat(created.getAcademicDetails().getBranch()).isEqualTo("IT");

        Student persisted = new Student();
        persisted.setId(102L);
        persisted.setUser(studentUser);
        persisted.setVerificationStatus(VerificationStatus.VERIFIED);
        persisted.setPlacementStatus(PlacementStatus.UNPLACED);
        studentMapper.applyProfileRequest(persisted, createReq);
        persisted.setCollegeName("JECRC Foundation");
        persisted.setBranch("IT");

        StudentProfileRequest updateReq = buildValidProfileRequest();
        updateReq.getAcademicDetails().setCollegeName("Other College");
        updateReq.getAcademicDetails().setBranch(null);
        updateReq.getPersonalInfo().setBio("Bio update while attempting blank branch");

        when(studentRepository.findDetailedByUserId(11L)).thenReturn(Optional.of(persisted));
        when(studentRepository.existsByEnrollmentNumberIgnoreCaseAndIdNot("23BCON009", 102L)).thenReturn(false);

        StudentProfileResponse updated = studentService.updateOwnProfile(11L, updateReq);
        assertThat(updated.getAcademicDetails().getCollegeName()).isEqualTo("JECRC Foundation");
        assertThat(updated.getAcademicDetails().getBranch()).isEqualTo("IT");
        assertThat(updated.getVerificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
    }

    private StudentProfileRequest buildValidProfileRequest() {
        PersonalInfoDto personal = new PersonalInfoDto();
        personal.setPhone("+91 9876543210");
        personal.setDateOfBirth(LocalDate.of(2005, 5, 12));
        personal.setGender(Gender.FEMALE);
        personal.setAddress("42 Park Street");
        personal.setCity("Jaipur");
        personal.setState("Rajasthan");
        personal.setPincode("302022");
        personal.setGithubUrl("https://github.com/neha");

        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName("JECRC University");
        academic.setCourse("B.Tech");
        academic.setBranch("CSE");
        academic.setEnrollmentNumber("23BCON009");
        academic.setCurrentSemester(7);
        academic.setGraduationYear(2027);
        academic.setCgpa(new BigDecimal("8.90"));
        academic.setActiveBacklogs(0);
        academic.setTotalBacklogs(0);

        EducationDetailsDto education = new EducationDetailsDto();
        education.setTenthBoard("CBSE");
        education.setTenthPassingYear(2021);
        education.setTenthPercentage(new BigDecimal("92.00"));
        education.setTwelfthBoard("CBSE");
        education.setTwelfthPassingYear(2023);
        education.setTwelfthPercentage(new BigDecimal("90.50"));

        CertificationDto cert = new CertificationDto();
        cert.setTitle("Spring Professional");
        cert.setIssuingOrganization("VMware");
        cert.setIssueDate(LocalDate.of(2025, 2, 1));

        StudentProfileRequest request = new StudentProfileRequest();
        request.setPersonalInfo(personal);
        request.setAcademicDetails(academic);
        request.setEducationDetails(education);
        request.setSkills(List.of("Java", "Spring Boot"));
        request.setCertifications(List.of(cert));
        return request;
    }
}
