package com.placement.student.service;

import com.placement.application.repository.ApplicationRepository;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.service.RefreshTokenService;
import com.placement.auth.service.UserAccountLookupService;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.common.response.PagedResponse;
import com.placement.resume.entity.Resume;
import com.placement.resume.repository.ResumeRepository;
import com.placement.resume.service.ResumeStorageService;
import com.placement.security.AdminScope;
import com.placement.security.AdminScopeResolver;
import com.placement.security.BranchAccessService;
import com.placement.student.dto.*;
import com.placement.student.entity.*;
import com.placement.student.repository.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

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

    @Mock
    private AdminScopeResolver adminScopeResolver;

    @Mock
    private ApplicationRepository applicationRepository;

    @Mock
    private ResumeRepository resumeRepository;

    @Mock
    private ResumeStorageService resumeStorageService;

    @Mock
    private RefreshTokenService refreshTokenService;

    private BranchAccessService branchAccessService;
    private ProfileCompletionCalculator completionCalculator;
    private StudentMapper studentMapper;
    private StudentService studentService;
    private User studentUser;
    private AdminScope superScope;
    private AdminScope itBranchScope;

    @BeforeEach
    void setUp() {
        branchAccessService = new BranchAccessService(adminScopeResolver);
        completionCalculator = new ProfileCompletionCalculator();
        studentMapper = new StudentMapper(completionCalculator);
        studentService = new StudentService(
                studentRepository,
                userAccountLookupService,
                completionCalculator,
                studentMapper,
                branchAccessService,
                applicationRepository,
                resumeRepository,
                resumeStorageService,
                refreshTokenService
        );

        superScope = new AdminScope(1L, UserRole.SUPER_ADMIN, null);
        itBranchScope = new AdminScope(2L, UserRole.BRANCH_ADMIN, DepartmentBranch.IT);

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

        when(userAccountLookupService.getRequiredUserForUpdate(11L)).thenReturn(studentUser);
        when(studentRepository.existsByUserId(11L)).thenReturn(false);
        when(studentRepository.existsByEnrollmentNumberIgnoreCase("23BCON009")).thenReturn(false);
        when(studentRepository.saveAndFlush(any(Student.class))).thenAnswer(inv -> {
            Student s = inv.getArgument(0);
            s.setId(101L);
            return s;
        });

        StudentProfileResponse response = studentService.createOwnProfile(11L, request);

        ArgumentCaptor<Student> captor = ArgumentCaptor.forClass(Student.class);
        verify(studentRepository).saveAndFlush(captor.capture());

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
        when(userAccountLookupService.getRequiredUserForUpdate(11L)).thenReturn(studentUser);

        assertThatThrownBy(() -> studentService.createOwnProfile(11L, buildValidProfileRequest()))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void createOwnProfile_rejectsDuplicateStudentProfileOrEnrollment() {
        when(userAccountLookupService.getRequiredUserForUpdate(11L)).thenReturn(studentUser);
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

        when(userAccountLookupService.getRequiredUserForUpdate(11L)).thenReturn(studentUser);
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
    void updateOwnProfile_resetsVerificationWhenNewlyProtectedAcademicAndEducationFieldsChange() {
        when(studentRepository.existsByEnrollmentNumberIgnoreCaseAndIdNot("23BCON009", 55L)).thenReturn(false);
        when(studentRepository.save(any(Student.class))).thenAnswer(inv -> inv.getArgument(0));

        // 1. totalBacklogs change
        assertAcademicChangeResetsVerification(req -> req.getAcademicDetails().setTotalBacklogs(2));
        // 2. gapYears change
        assertAcademicChangeResetsVerification(req -> req.getEducationDetails().setGapYears(1));
        // 3. tenthPassingYear change
        assertAcademicChangeResetsVerification(req -> req.getEducationDetails().setTenthPassingYear(2020));
        // 4. twelfthPassingYear change
        assertAcademicChangeResetsVerification(req -> req.getEducationDetails().setTwelfthPassingYear(2022));
        // 5. diplomaPassingYear null -> value and value -> null
        assertAcademicChangeResetsVerification(req -> req.getEducationDetails().setDiplomaPassingYear(2024));
        assertAcademicChangeResetsVerification(
                base -> base.getEducationDetails().setDiplomaPassingYear(2024),
                req -> req.getEducationDetails().setDiplomaPassingYear(null)
        );
        // 6. totalCredits null -> value and value -> null
        assertAcademicChangeResetsVerification(req -> req.getEducationDetails().setTotalCredits(new BigDecimal("160.00")));
        assertAcademicChangeResetsVerification(
                base -> base.getEducationDetails().setTotalCredits(new BigDecimal("160.00")),
                req -> req.getEducationDetails().setTotalCredits(null)
        );

        // 7. Unchanged values (including null totalBacklogs normalizing to activeBacklogs=0) preserve VERIFIED
        Student existing = new Student();
        existing.setId(55L);
        existing.setUser(studentUser);
        existing.setVerificationStatus(VerificationStatus.VERIFIED);
        existing.setPlacementStatus(PlacementStatus.UNPLACED);
        studentMapper.applyProfileRequest(existing, buildValidProfileRequest());

        StudentProfileRequest unchanged = buildValidProfileRequest();
        unchanged.getAcademicDetails().setTotalBacklogs(null);
        unchanged.getEducationDetails().setGapYears(null);
        when(studentRepository.findDetailedByUserId(11L)).thenReturn(Optional.of(existing));

        StudentProfileResponse preserved = studentService.updateOwnProfile(11L, unchanged);
        assertThat(preserved.getVerificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
    }

    private void assertAcademicChangeResetsVerification(java.util.function.Consumer<StudentProfileRequest> mutator) {
        assertAcademicChangeResetsVerification(req -> {}, mutator);
    }

    private void assertAcademicChangeResetsVerification(
            java.util.function.Consumer<StudentProfileRequest> baselineMutator,
            java.util.function.Consumer<StudentProfileRequest> updateMutator
    ) {
        StudentProfileRequest baseline = buildValidProfileRequest();
        baselineMutator.accept(baseline);

        Student existing = new Student();
        existing.setId(55L);
        existing.setUser(studentUser);
        existing.setVerificationStatus(VerificationStatus.VERIFIED);
        existing.setPlacementStatus(PlacementStatus.UNPLACED);
        studentMapper.applyProfileRequest(existing, baseline);

        StudentProfileRequest updateRequest = buildValidProfileRequest();
        updateMutator.accept(updateRequest);

        when(studentRepository.findDetailedByUserId(11L)).thenReturn(Optional.of(existing));
        StudentProfileResponse response = studentService.updateOwnProfile(11L, updateRequest);
        assertThat(response.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);
    }

    @Test
    void updateVerificationStatus_requiresRemarksWhenRejected() {
        when(adminScopeResolver.resolveForUser(1L)).thenReturn(superScope);

        Student existing = new Student();
        existing.setId(55L);
        existing.setUser(studentUser);
        when(studentRepository.findDetailedById(55L)).thenReturn(Optional.of(existing));

        StudentVerificationRequest rejectWithoutRemarks = new StudentVerificationRequest();
        rejectWithoutRemarks.setVerificationStatus(VerificationStatus.REJECTED);
        rejectWithoutRemarks.setVerificationRemarks("   ");

        assertThatThrownBy(() -> studentService.updateVerificationStatus(1L, 55L, rejectWithoutRemarks))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("remarks");
    }

    @Test
    void createProfileByAdmin_rejectsNonStudentTargetUser() {
        when(adminScopeResolver.resolveForUser(1L)).thenReturn(superScope);

        User companyUser = new User();
        companyUser.setId(99L);
        companyUser.setRole(UserRole.COMPANY);

        AdminCreateStudentRequest adminReq = new AdminCreateStudentRequest();
        adminReq.setUserId(99L);
        adminReq.setAcademicDetails(buildValidProfileRequest().getAcademicDetails());

        when(userAccountLookupService.getRequiredUserForUpdate(99L)).thenReturn(companyUser);

        assertThatThrownBy(() -> studentService.createProfileByAdmin(1L, adminReq))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void deleteStudent_throwsWhenNotFound() {
        when(adminScopeResolver.resolveForUser(1L)).thenReturn(superScope);
        when(studentRepository.findUserIdByStudentId(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> studentService.deleteStudent(1L, 404L))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(applicationRepository, resumeRepository, resumeStorageService, refreshTokenService);
    }

    @Test
    void deleteStudent_rejectsWithConflictWhenApplicationsExistAndLocksUserBeforeStudent() {
        Student student = new Student();
        student.setId(101L);
        student.setUser(studentUser);

        when(adminScopeResolver.resolveForUser(1L)).thenReturn(superScope);
        when(studentRepository.findUserIdByStudentId(101L)).thenReturn(Optional.of(11L));
        when(userAccountLookupService.getRequiredUserForUpdate(11L)).thenReturn(studentUser);
        when(studentRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(student));
        when(applicationRepository.existsByStudentId(101L)).thenReturn(true);

        assertThatThrownBy(() -> studentService.deleteStudent(1L, 101L))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Cannot delete student because application history exists");

        assertThat(studentUser.isEnabled()).isTrue();
        InOrder inOrder = inOrder(userAccountLookupService, studentRepository, applicationRepository);
        inOrder.verify(studentRepository).findUserIdByStudentId(101L);
        inOrder.verify(userAccountLookupService).getRequiredUserForUpdate(11L);
        inOrder.verify(studentRepository).findByIdForUpdate(101L);
        inOrder.verify(applicationRepository).existsByStudentId(101L);
        verify(studentRepository, never()).delete(any(Student.class));
        verifyNoInteractions(resumeRepository, resumeStorageService, refreshTokenService);
    }

    @Test
    void deleteStudent_deletesResumesDisablesUserRevokesTokensAndCleansUpFiles() {
        Student student = new Student();
        student.setId(101L);
        student.setUser(studentUser);

        Resume v2 = new Resume();
        v2.setId(22L);
        v2.setStorageKey("students/101/v2.pdf");
        Resume v1 = new Resume();
        v1.setId(21L);
        v1.setStorageKey("students/101/v1.pdf");
        List<Resume> resumes = List.of(v2, v1);

        when(adminScopeResolver.resolveForUser(1L)).thenReturn(superScope);
        when(studentRepository.findUserIdByStudentId(101L)).thenReturn(Optional.of(11L));
        when(userAccountLookupService.getRequiredUserForUpdate(11L)).thenReturn(studentUser);
        when(studentRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(student));
        when(applicationRepository.existsByStudentId(101L)).thenReturn(false);
        when(resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(101L)).thenReturn(resumes);

        studentService.deleteStudent(1L, 101L);

        assertThat(studentUser.isEnabled()).isFalse();
        InOrder inOrder = inOrder(
                userAccountLookupService,
                studentRepository,
                applicationRepository,
                resumeRepository,
                refreshTokenService,
                resumeStorageService
        );
        inOrder.verify(studentRepository).findUserIdByStudentId(101L);
        inOrder.verify(userAccountLookupService).getRequiredUserForUpdate(11L);
        inOrder.verify(studentRepository).findByIdForUpdate(101L);
        inOrder.verify(applicationRepository).existsByStudentId(101L);
        inOrder.verify(resumeRepository).findAllByStudentIdOrderByVersionNumberDesc(101L);
        inOrder.verify(resumeRepository).deleteAll(resumes);
        inOrder.verify(resumeRepository).flush();
        inOrder.verify(studentRepository).delete(student);
        inOrder.verify(studentRepository).flush();
        inOrder.verify(refreshTokenService).revokeAllUserTokens(11L);
        inOrder.verify(resumeStorageService).deleteRequired("students/101/v2.pdf");
        inOrder.verify(resumeStorageService).deleteRequired("students/101/v1.pdf");
    }

    @Test
    void createAndUpdateProfile_silentlyOverwriteSpoofedOrBlankBranchFromAuthoritativeUserBranch() {
        studentUser.setEmail("pranay.gupta.it27@jecrc.ac.in");
        studentUser.setInstitution(Institution.JECRC_FOUNDATION);
        studentUser.setBranch(DepartmentBranch.IT);

        StudentProfileRequest createReq = buildValidProfileRequest();
        createReq.getAcademicDetails().setBranch("CSE");

        when(userAccountLookupService.getRequiredUserForUpdate(11L)).thenReturn(studentUser);
        when(studentRepository.existsByUserId(11L)).thenReturn(false);
        when(studentRepository.existsByEnrollmentNumberIgnoreCase("23BCON009")).thenReturn(false);
        when(studentRepository.saveAndFlush(any(Student.class))).thenAnswer(inv -> {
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
        when(studentRepository.save(any(Student.class))).thenAnswer(inv -> inv.getArgument(0));

        StudentProfileResponse updated = studentService.updateOwnProfile(11L, updateReq);
        assertThat(updated.getAcademicDetails().getCollegeName()).isEqualTo("JECRC Foundation");
        assertThat(updated.getAcademicDetails().getBranch()).isEqualTo("IT");
        assertThat(updated.getVerificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
    }

    @Test
    void listStudents_enforcesSuperAdminBranchValidationAndBranchAdminIsolation() {
        when(adminScopeResolver.resolveForUser(1L)).thenReturn(superScope);
        when(adminScopeResolver.resolveForUser(2L)).thenReturn(itBranchScope);

        Pageable validPageable = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "updatedAt"));
        when(studentRepository.findSummaryPage(any(Specification.class), eq(validPageable)))
                .thenReturn(new PageImpl<>(List.of(), validPageable, 0));

        // SUPER_ADMIN succeeds with null (all 8 branches) and valid Foundation branch
        studentService.listStudents(1L, null, null, null, null, null, null, null, validPageable);
        studentService.listStudents(1L, "cse", null, null, null, null, null, null, validPageable);

        // Unsupported branch rejected with 400
        assertThatThrownBy(() -> studentService.listStudents(
                1L, "BIOTECH", null, null, null, null, null, null, validPageable))
                .isInstanceOf(BadRequestException.class);

        // BRANCH_ADMIN succeeds when omitting branch or specifying own branch
        studentService.listStudents(2L, null, null, null, null, null, null, null, validPageable);
        studentService.listStudents(2L, "it", null, null, null, null, null, null, validPageable);

        // BRANCH_ADMIN rejected with 403 on cross-branch or invalid query param
        assertThatThrownBy(() -> studentService.listStudents(
                2L, "CSE", null, null, null, null, null, null, validPageable))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> studentService.listStudents(
                2L, "BIOTECH", null, null, null, null, null, null, validPageable))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void listStudents_rejectsInvalidAndSensitiveSortFields() {
        when(adminScopeResolver.resolveForUser(1L)).thenReturn(superScope);

        Pageable invalidSwaggerSort = PageRequest.of(0, 1, Sort.by("[\"string\"]"));
        assertThatThrownBy(() -> studentService.listStudents(
                1L, null, null, null, null, null, null, null, invalidSwaggerSort))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported sort field");

        Pageable passwordSort = PageRequest.of(0, 10, Sort.by("user.password"));
        assertThatThrownBy(() -> studentService.listStudents(
                1L, null, null, null, null, null, null, null, passwordSort))
                .isInstanceOf(BadRequestException.class);

        verify(studentRepository, never()).findSummaryPage(any(Specification.class), any(Pageable.class));
    }

    @Test
    void branchAdmin_cannotReadCreateModifyOrDeleteStudentsOutsideAssignedBranch() {
        when(adminScopeResolver.resolveForUser(2L)).thenReturn(itBranchScope);

        User cseUser = new User();
        cseUser.setId(88L);
        cseUser.setFullName("CSE Student");
        cseUser.setEmail("student.cse27@jecrc.ac.in");
        cseUser.setRole(UserRole.STUDENT);
        cseUser.setInstitution(Institution.JECRC_FOUNDATION);
        cseUser.setBranch(DepartmentBranch.CSE);
        cseUser.setEnabled(true);

        Student cseStudent = new Student();
        cseStudent.setId(201L);
        cseStudent.setUser(cseUser);
        cseStudent.setCollegeName("JECRC Foundation");
        cseStudent.setBranch("CSE");
        cseStudent.setCourse("B.Tech");
        cseStudent.setEnrollmentNumber("23EJCSE001");
        cseStudent.setCurrentSemester(7);
        cseStudent.setGraduationYear(2027);
        cseStudent.setCgpa(new BigDecimal("8.40"));
        cseStudent.setVerificationStatus(VerificationStatus.PENDING);
        cseStudent.setPlacementStatus(PlacementStatus.UNPLACED);

        when(studentRepository.findDetailedById(201L)).thenReturn(Optional.of(cseStudent));

        assertThatThrownBy(() -> studentService.getStudentById(2L, 201L))
                .isInstanceOf(ForbiddenOperationException.class);

        StudentProfileRequest updateReq = buildValidProfileRequest();
        updateReq.getAcademicDetails().setBranch("IT"); // spoofed attempt
        assertThatThrownBy(() -> studentService.updateStudentByAdmin(2L, 201L, updateReq))
                .isInstanceOf(ForbiddenOperationException.class);

        StudentVerificationRequest verifyReq = new StudentVerificationRequest();
        verifyReq.setVerificationStatus(VerificationStatus.VERIFIED);
        assertThatThrownBy(() -> studentService.updateVerificationStatus(2L, 201L, verifyReq))
                .isInstanceOf(ForbiddenOperationException.class);

        StudentPlacementStatusRequest placementReq = new StudentPlacementStatusRequest();
        placementReq.setPlacementStatus(PlacementStatus.PLACED);
        assertThatThrownBy(() -> studentService.updatePlacementStatus(2L, 201L, placementReq))
                .isInstanceOf(ForbiddenOperationException.class);

        // Creating profile for a CSE student userId with spoofed branch=IT must fail 403
        AdminCreateStudentRequest adminCreate = new AdminCreateStudentRequest();
        adminCreate.setUserId(88L);
        adminCreate.setAcademicDetails(buildValidProfileRequest().getAcademicDetails());
        adminCreate.getAcademicDetails().setBranch("IT");
        when(userAccountLookupService.getRequiredUserForUpdate(88L)).thenReturn(cseUser);
        assertThatThrownBy(() -> studentService.createProfileByAdmin(2L, adminCreate))
                .isInstanceOf(ForbiddenOperationException.class);

        // BRANCH_ADMIN cannot delete students
        assertThatThrownBy(() -> studentService.deleteStudent(2L, 201L))
                .isInstanceOf(ForbiddenOperationException.class);

        verify(studentRepository, never()).save(any());
        verify(studentRepository, never()).saveAndFlush(any());
        verify(studentRepository, never()).delete(any(Student.class));
    }

    @Test
    void listUnprofiledStudentUsers_enforcesBranchScopeAndSortAllowlist() {
        when(adminScopeResolver.resolveForUser(1L)).thenReturn(superScope);
        when(adminScopeResolver.resolveForUser(2L)).thenReturn(itBranchScope);

        User unprofiledIt = new User();
        unprofiledIt.setId(55L);
        unprofiledIt.setFullName("Rohan Mehta");
        unprofiledIt.setEmail("rohan.mehta.it27@jecrc.ac.in");
        unprofiledIt.setRole(UserRole.STUDENT);
        unprofiledIt.setInstitution(Institution.JECRC_FOUNDATION);
        unprofiledIt.setBranch(DepartmentBranch.IT);

        Pageable pageable = PageRequest.of(0, 10, Sort.by("createdAt").descending());
        when(studentRepository.findUnprofiledStudentUsers(null, "%rohan%", pageable))
                .thenReturn(new PageImpl<>(List.of(unprofiledIt), pageable, 1));
        when(studentRepository.findUnprofiledStudentUsers(DepartmentBranch.IT, null, pageable))
                .thenReturn(new PageImpl<>(List.of(unprofiledIt), pageable, 1));

        PagedResponse<UnprofiledStudentUserResponse> superRes = studentService.listUnprofiledStudentUsers(
                1L, null, "  Rohan ", pageable
        );
        assertThat(superRes.getContent()).hasSize(1);
        assertThat(superRes.getContent().get(0).getUserId()).isEqualTo(55L);
        assertThat(superRes.getContent().get(0).getBranch()).isEqualTo(DepartmentBranch.IT);

        PagedResponse<UnprofiledStudentUserResponse> branchRes = studentService.listUnprofiledStudentUsers(
                2L, null, null, pageable
        );
        assertThat(branchRes.getContent()).hasSize(1);

        assertThatThrownBy(() -> studentService.listUnprofiledStudentUsers(2L, "CSE", null, pageable))
                .isInstanceOf(ForbiddenOperationException.class);

        Pageable invalidSort = PageRequest.of(0, 10, Sort.by("password"));
        assertThatThrownBy(() -> studentService.listUnprofiledStudentUsers(1L, null, null, invalidSort))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported sort field 'password'");
    }

    @Test
    void fallbackBranchPersistence_enforcesEightOfficialBranchesAndRejectsAi() {
        User nonFoundationUser = new User();
        nonFoundationUser.setId(91L);
        nonFoundationUser.setFullName("Fallback Student");
        nonFoundationUser.setEmail("fallback@college.edu");
        nonFoundationUser.setRole(UserRole.STUDENT);
        nonFoundationUser.setBranch(null);

        when(userAccountLookupService.getRequiredUserForUpdate(91L)).thenReturn(nonFoundationUser);
        when(studentRepository.existsByUserId(91L)).thenReturn(false);
        when(studentRepository.existsByEnrollmentNumberIgnoreCase("23BCON009")).thenReturn(false);

        StudentProfileRequest aiReq = buildValidProfileRequest();
        aiReq.getAcademicDetails().setBranch("AI");
        assertThatThrownBy(() -> studentService.createOwnProfile(91L, aiReq))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported branch code 'AI'");

        when(studentRepository.saveAndFlush(any(Student.class))).thenAnswer(inv -> {
            Student s = inv.getArgument(0);
            s.setId(301L);
            return s;
        });

        for (DepartmentBranch officialBranch : DepartmentBranch.values()) {
            StudentProfileRequest validReq = buildValidProfileRequest();
            validReq.getAcademicDetails().setBranch(" " + officialBranch.getCode().toLowerCase() + " ");
            StudentProfileResponse saved = studentService.createOwnProfile(91L, validReq);
            assertThat(saved.getAcademicDetails().getBranch()).isEqualTo(officialBranch.getCode());
        }
    }

    @Test
    void createOwnProfile_convertsConcurrentDataIntegrityViolationToDuplicateResource() {
        when(userAccountLookupService.getRequiredUserForUpdate(11L)).thenReturn(studentUser);
        when(studentRepository.existsByUserId(11L)).thenReturn(false, true);
        when(studentRepository.existsByEnrollmentNumberIgnoreCase("23BCON009")).thenReturn(false);
        when(studentRepository.saveAndFlush(any(Student.class)))
                .thenThrow(new DataIntegrityViolationException("Duplicate entry for user_id"));

        assertThatThrownBy(() -> studentService.createOwnProfile(11L, buildValidProfileRequest()))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Student profile already exists for this user");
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
