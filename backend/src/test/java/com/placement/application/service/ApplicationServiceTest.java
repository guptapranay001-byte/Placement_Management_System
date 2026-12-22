package com.placement.application.service;

import com.placement.application.dto.ApplicationResponse;
import com.placement.application.dto.ApplyDriveRequest;
import com.placement.application.dto.UpdateApplicationStatusRequest;
import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.application.repository.ApplicationRepository;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.repository.CompanyRepository;
import com.placement.config.ApplicationProperties;
import com.placement.placement.entity.DriveStatus;
import com.placement.placement.entity.EmploymentType;
import com.placement.placement.entity.PlacementDrive;
import com.placement.placement.entity.WorkMode;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.placement.service.DriveEligibilityCalculator;
import com.placement.resume.entity.Resume;
import com.placement.resume.repository.ResumeRepository;
import com.placement.security.AdminScope;
import com.placement.security.AdminScopeResolver;
import com.placement.security.BranchAccessService;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ApplicationServiceTest {

    @Mock
    private ApplicationRepository applicationRepository;
    @Mock
    private StudentRepository studentRepository;
    @Mock
    private PlacementDriveRepository driveRepository;
    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private ResumeRepository resumeRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private AdminScopeResolver adminScopeResolver;

    private ApplicationProperties applicationProperties;
    private ApplicationService applicationService;

    private Student eligibleStudent;
    private PlacementDrive openDrive;
    private Company company;
    private Resume activeResume;

    @BeforeEach
    void setUp() {
        applicationProperties = new ApplicationProperties();
        applicationService = new ApplicationService(
                applicationRepository,
                studentRepository,
                driveRepository,
                companyRepository,
                resumeRepository,
                new DriveEligibilityCalculator(),
                new ApplicationMapper(),
                applicationProperties,
                eventPublisher,
                new BranchAccessService(adminScopeResolver),
                Clock.systemDefaultZone()
        );
        lenient().when(adminScopeResolver.resolveForUser(1L))
                .thenReturn(new AdminScope(1L, UserRole.SUPER_ADMIN, null));

        User studentUser = new User();
        studentUser.setId(10L);
        studentUser.setFullName("Ishita Verma");
        studentUser.setEmail("ishita@college.edu");
        studentUser.setRole(UserRole.STUDENT);

        eligibleStudent = new Student();
        eligibleStudent.setId(100L);
        eligibleStudent.setUser(studentUser);
        eligibleStudent.setCollegeName("JECRC");
        eligibleStudent.setCourse("B.Tech");
        eligibleStudent.setBranch("CSE");
        eligibleStudent.setEnrollmentNumber("23BCON100");
        eligibleStudent.setCurrentSemester(7);
        eligibleStudent.setGraduationYear(2027);
        eligibleStudent.setCgpa(new BigDecimal("8.75"));
        eligibleStudent.setActiveBacklogs(0);
        eligibleStudent.setSkills(Set.of("Java", "Spring Boot"));
        eligibleStudent.setVerificationStatus(VerificationStatus.VERIFIED);
        eligibleStudent.setPlacementStatus(PlacementStatus.UNPLACED);

        User companyUser = new User();
        companyUser.setId(20L);
        companyUser.setFullName("Recruiter Lead");
        companyUser.setEmail("hr@acme.com");
        companyUser.setRole(UserRole.COMPANY);

        company = new Company();
        company.setId(5L);
        company.setUser(companyUser);
        company.setCompanyName("Acme Corp");
        company.setIndustry("Software");
        company.setVerificationStatus(CompanyVerificationStatus.VERIFIED);

        LocalDateTime now = LocalDateTime.now();
        openDrive = new PlacementDrive();
        openDrive.setId(50L);
        openDrive.setCompany(company);
        openDrive.setJobTitle("Backend Engineer");
        openDrive.setJobLocation("Bengaluru");
        openDrive.setWorkMode(WorkMode.HYBRID);
        openDrive.setEmploymentType(EmploymentType.FULL_TIME);
        openDrive.setMinCgpa(new BigDecimal("7.50"));
        openDrive.setMaxActiveBacklogs(0);
        openDrive.setEligibleBranches(Set.of("CSE", "IT"));
        openDrive.setEligibleGraduationYears(Set.of(2027));
        openDrive.setRequiredSkills(Set.of("Java"));
        openDrive.setStatus(DriveStatus.OPEN);
        openDrive.setApplicationOpeningDate(now.minusDays(1));
        openDrive.setApplicationClosingDate(now.plusDays(7));

        activeResume = new Resume();
        activeResume.setId(77L);
        activeResume.setStudent(eligibleStudent);
        activeResume.setOriginalFilename("Ishita_Resume.pdf");
        activeResume.setStorageFilename("uuid-secret.pdf");
        activeResume.setStorageKey("student-100/uuid-secret.pdf");
        activeResume.setVersionNumber(2);
        activeResume.setActive(true);
    }

    @Test
    void applyToDrive_succeedsAttachesActiveResumeAndHidesInternalRemarks() {
        ApplyDriveRequest req = new ApplyDriveRequest();
        req.setDriveId(50L);

        when(studentRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(eligibleStudent));
        when(driveRepository.lockById(50L)).thenReturn(Optional.of(openDrive));
        when(driveRepository.findDetailedById(50L)).thenReturn(Optional.of(openDrive));
        when(applicationRepository.existsByStudentIdAndDriveId(100L, 50L)).thenReturn(false);
        when(resumeRepository.findByStudentIdAndActiveTrue(100L)).thenReturn(Optional.of(activeResume));
        when(applicationRepository.saveAndFlush(any(Application.class))).thenAnswer(inv -> {
            Application a = inv.getArgument(0);
            a.setId(500L);
            a.setRemarks("Internal screening note");
            return a;
        });

        ApplicationResponse response = applicationService.applyToDrive(10L, req);

        InOrder applyOrder = inOrder(studentRepository, driveRepository);
        applyOrder.verify(studentRepository).findByUserIdForUpdate(10L);
        applyOrder.verify(driveRepository).lockById(50L);
        applyOrder.verify(driveRepository).findDetailedById(50L);

        assertThat(response.getId()).isEqualTo(500L);
        assertThat(response.getStatus()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(response.isResumeAvailable()).isTrue();
        assertThat(response.getResumeId()).isEqualTo(77L);
        assertThat(response.getResumeOriginalFilename()).isEqualTo("Ishita_Resume.pdf");
        assertThat(response.getResumeVersionNumber()).isEqualTo(2);
        assertThat(response.getRemarks()).isNull();

        ArgumentCaptor<Application> captor = ArgumentCaptor.forClass(Application.class);
        verify(applicationRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getResume()).isEqualTo(activeResume);
    }

    @Test
    void applyToDrive_handlesMissingActiveResumeAccordingToConfigRule() {
        ApplyDriveRequest req = new ApplyDriveRequest();
        req.setDriveId(50L);

        when(studentRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(eligibleStudent));
        when(driveRepository.lockById(50L)).thenReturn(Optional.of(openDrive));
        when(driveRepository.findDetailedById(50L)).thenReturn(Optional.of(openDrive));
        when(applicationRepository.existsByStudentIdAndDriveId(100L, 50L)).thenReturn(false);
        when(resumeRepository.findByStudentIdAndActiveTrue(100L)).thenReturn(Optional.empty());
        when(applicationRepository.saveAndFlush(any(Application.class))).thenAnswer(inv -> inv.getArgument(0));

        // Optional by default
        ApplicationResponse optionalRes = applicationService.applyToDrive(10L, req);
        assertThat(optionalRes.isResumeAvailable()).isFalse();
        assertThat(optionalRes.getResumeId()).isNull();

        // Mandatory when enabled
        applicationProperties.setRequireActiveResume(true);
        assertThatThrownBy(() -> applicationService.applyToDrive(10L, req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("active resume is required");
    }

    @Test
    void applyToDrive_preventsDuplicateApplicationsAndConcurrentConstraintViolation() {
        ApplyDriveRequest req = new ApplyDriveRequest();
        req.setDriveId(50L);

        when(studentRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(eligibleStudent));
        when(driveRepository.lockById(50L)).thenReturn(Optional.of(openDrive));
        when(driveRepository.findDetailedById(50L)).thenReturn(Optional.of(openDrive));
        when(applicationRepository.existsByStudentIdAndDriveId(100L, 50L)).thenReturn(true);

        assertThatThrownBy(() -> applicationService.applyToDrive(10L, req))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("already applied");

        when(applicationRepository.existsByStudentIdAndDriveId(100L, 50L)).thenReturn(false);
        when(resumeRepository.findByStudentIdAndActiveTrue(100L)).thenReturn(Optional.of(activeResume));
        when(applicationRepository.saveAndFlush(any(Application.class)))
                .thenThrow(new DataIntegrityViolationException("uk_applications_student_drive"));

        assertThatThrownBy(() -> applicationService.applyToDrive(10L, req))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("already applied");
    }

    @Test
    void applyToDrive_rejectsClosedDriveOutsideWindowAndIneligibleStudent() {
        ApplyDriveRequest req = new ApplyDriveRequest();
        req.setDriveId(50L);
        when(studentRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(eligibleStudent));
        when(driveRepository.lockById(50L)).thenReturn(Optional.of(openDrive));
        when(driveRepository.findDetailedById(50L)).thenReturn(Optional.of(openDrive));

        // Closed drive
        openDrive.setStatus(DriveStatus.CLOSED);
        assertThatThrownBy(() -> applicationService.applyToDrive(10L, req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("not open");

        // Outside application period
        openDrive.setStatus(DriveStatus.OPEN);
        openDrive.setApplicationOpeningDate(LocalDateTime.now().plusDays(1));
        assertThatThrownBy(() -> applicationService.applyToDrive(10L, req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("only accepted between");

        // Ineligible (PLACED)
        openDrive.setApplicationOpeningDate(LocalDateTime.now().minusDays(1));
        eligibleStudent.setPlacementStatus(PlacementStatus.PLACED);
        when(applicationRepository.existsByStudentIdAndDriveId(100L, 50L)).thenReturn(false);

        assertThatThrownBy(() -> applicationService.applyToDrive(10L, req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("UNPLACED");

        // Ineligible (insufficient CGPA)
        eligibleStudent.setPlacementStatus(PlacementStatus.UNPLACED);
        eligibleStudent.setCgpa(new BigDecimal("6.50"));

        assertThatThrownBy(() -> applicationService.applyToDrive(10L, req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("not eligible");
    }

    @Test
    void applyToDrive_throwsNotFoundWhenDriveLockReturnsEmpty() {
        ApplyDriveRequest req = new ApplyDriveRequest();
        req.setDriveId(404L);

        when(studentRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(eligibleStudent));
        when(driveRepository.lockById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> applicationService.applyToDrive(10L, req))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("404");

        verify(driveRepository, never()).findDetailedById(404L);
        verifyNoInteractions(applicationRepository);
    }

    @Test
    void studentOwnershipAndWithdrawRules_areEnforced() {
        Application app = buildApplication(ApplicationStatus.APPLIED);
        Student other = otherStudent(101L, 99L);
        when(studentRepository.findByUserId(99L)).thenReturn(Optional.of(other));
        when(studentRepository.findByUserIdForUpdate(99L)).thenReturn(Optional.of(other));
        when(applicationRepository.findStudentIdById(500L)).thenReturn(Optional.of(100L));
        when(applicationRepository.findDetailedById(500L)).thenReturn(Optional.of(app));

        assertThatThrownBy(() -> applicationService.getMyApplication(99L, 500L))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> applicationService.withdrawMyApplication(99L, 500L))
                .isInstanceOf(ForbiddenOperationException.class);

        when(studentRepository.findByUserIdForUpdate(10L)).thenReturn(Optional.of(eligibleStudent));
        when(applicationRepository.lockById(500L)).thenReturn(Optional.of(app));
        when(applicationRepository.saveAndFlush(any(Application.class))).thenAnswer(inv -> inv.getArgument(0));

        ApplicationResponse withdrawn = applicationService.withdrawMyApplication(10L, 500L);
        assertThat(withdrawn.getStatus()).isEqualTo(ApplicationStatus.WITHDRAWN);
        assertThat(withdrawn.getWithdrawnAt()).isNotNull();

        InOrder withdrawOrder = inOrder(studentRepository, applicationRepository);
        withdrawOrder.verify(studentRepository).findByUserIdForUpdate(10L);
        withdrawOrder.verify(applicationRepository).findStudentIdById(500L);
        withdrawOrder.verify(applicationRepository).lockById(500L);
        withdrawOrder.verify(applicationRepository).findDetailedById(500L);

        assertThatThrownBy(() -> applicationService.withdrawMyApplication(10L, 500L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Cannot withdraw");
    }

    @Test
    void statusTransitionsAndRejectionValidation_enforceStateMachine() {
        Application app = buildApplication(ApplicationStatus.APPLIED);
        when(applicationRepository.findStudentIdById(500L)).thenReturn(Optional.of(100L));
        when(studentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(eligibleStudent));
        when(applicationRepository.lockById(500L)).thenReturn(Optional.of(app));
        when(applicationRepository.findDetailedById(500L)).thenReturn(Optional.of(app));
        when(applicationRepository.saveAndFlush(any(Application.class))).thenAnswer(inv -> inv.getArgument(0));

        // Cannot skip from APPLIED directly to SELECTED
        UpdateApplicationStatusRequest skipToSelected = new UpdateApplicationStatusRequest();
        skipToSelected.setStatus(ApplicationStatus.SELECTED);
        assertThatThrownBy(() -> applicationService.updateApplicationStatusByAdmin(1L, 500L, skipToSelected))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Invalid status transition");

        // Reviewer cannot set WITHDRAWN
        UpdateApplicationStatusRequest forceWithdraw = new UpdateApplicationStatusRequest();
        forceWithdraw.setStatus(ApplicationStatus.WITHDRAWN);
        assertThatThrownBy(() -> applicationService.updateApplicationStatusByAdmin(1L, 500L, forceWithdraw))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("applying student");

        // APPLIED -> UNDER_REVIEW
        UpdateApplicationStatusRequest reviewReq = new UpdateApplicationStatusRequest();
        reviewReq.setStatus(ApplicationStatus.UNDER_REVIEW);
        reviewReq.setRemarks("Strong backend projects");
        ApplicationResponse reviewed = applicationService.updateApplicationStatusByAdmin(1L, 500L, reviewReq);
        assertThat(reviewed.getStatus()).isEqualTo(ApplicationStatus.UNDER_REVIEW);
        assertThat(reviewed.getRemarks()).isEqualTo("Strong backend projects");

        // UNDER_REVIEW -> REJECTED requires non-blank rejectionReason
        UpdateApplicationStatusRequest missingReasonReject = new UpdateApplicationStatusRequest();
        missingReasonReject.setStatus(ApplicationStatus.REJECTED);
        assertThatThrownBy(() -> applicationService.updateApplicationStatusByAdmin(1L, 500L, missingReasonReject))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Rejection reason is required");

        // Reject with reason
        UpdateApplicationStatusRequest rejectReq = new UpdateApplicationStatusRequest();
        rejectReq.setStatus(ApplicationStatus.REJECTED);
        rejectReq.setRejectionReason("Did not meet coding cutoff");
        ApplicationResponse rejected = applicationService.updateApplicationStatusByAdmin(1L, 500L, rejectReq);
        assertThat(rejected.getStatus()).isEqualTo(ApplicationStatus.REJECTED);
        assertThat(rejected.getRejectionReason()).isEqualTo("Did not meet coding cutoff");

        // Cannot reopen REJECTED
        UpdateApplicationStatusRequest reopen = new UpdateApplicationStatusRequest();
        reopen.setStatus(ApplicationStatus.SHORTLISTED);
        assertThatThrownBy(() -> applicationService.updateApplicationStatusByAdmin(1L, 500L, reopen))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Invalid status transition");
    }

    @Test
    void companyOwnershipChecks_rejectCrossCompanyAccess() {
        Company otherCompany = new Company();
        otherCompany.setId(9L);
        otherCompany.setCompanyName("Other Inc");

        Application driveApp = buildApplication(ApplicationStatus.APPLIED);

        when(companyRepository.findDetailedByUserId(90L)).thenReturn(Optional.of(otherCompany));
        when(driveRepository.findDetailedById(50L)).thenReturn(Optional.of(openDrive));
        when(applicationRepository.findStudentIdById(500L)).thenReturn(Optional.of(100L));
        when(studentRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(eligibleStudent));
        when(applicationRepository.lockById(500L)).thenReturn(Optional.of(driveApp));
        when(applicationRepository.findDetailedById(500L)).thenReturn(Optional.of(driveApp));

        assertThatThrownBy(() -> applicationService.listDriveApplicantsForCompany(
                90L, 50L, null, null, null, null, null, null, PageRequest.of(0, 10)
        )).isInstanceOf(ForbiddenOperationException.class);

        UpdateApplicationStatusRequest req = new UpdateApplicationStatusRequest();
        req.setStatus(ApplicationStatus.UNDER_REVIEW);
        assertThatThrownBy(() -> applicationService.updateApplicationStatusByCompany(90L, 500L, req))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    private Application buildApplication(ApplicationStatus status) {
        Application app = new Application();
        app.setId(500L);
        app.setStudent(eligibleStudent);
        app.setDrive(openDrive);
        app.setResume(activeResume);
        app.setStatus(status);
        return app;
    }

    private Student otherStudent(Long studentId, Long userId) {
        User user = new User();
        user.setId(userId);
        user.setFullName("Other Student");
        user.setEmail("other@college.edu");
        Student s = new Student();
        s.setId(studentId);
        s.setUser(user);
        return s;
    }
}
