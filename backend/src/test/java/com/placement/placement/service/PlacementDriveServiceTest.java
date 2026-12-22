package com.placement.placement.service;

import com.placement.application.repository.ApplicationRepository;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.repository.CompanyRepository;
import com.placement.interview.repository.InterviewRepository;
import com.placement.offer.repository.OfferRepository;
import com.placement.placement.dto.*;
import com.placement.placement.entity.*;
import com.placement.placement.repository.PlacementDriveRepository;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PlacementDriveServiceTest {

    @Mock
    private PlacementDriveRepository driveRepository;
    @Mock
    private CompanyRepository companyRepository;
    @Mock
    private StudentRepository studentRepository;
    @Mock
    private AdminScopeResolver adminScopeResolver;
    @Mock
    private ApplicationRepository applicationRepository;
    @Mock
    private InterviewRepository interviewRepository;
    @Mock
    private OfferRepository offerRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private BranchAccessService branchAccessService;
    private PlacementDriveMapper driveMapper;
    private DriveEligibilityCalculator eligibilityCalculator;
    private PlacementDriveService driveService;
    private Company verifiedCompany;
    private AdminScope superScope;
    private AdminScope cseBranchScope;
    private AdminScope csaiBranchScope;

    @BeforeEach
    void setUp() {
        branchAccessService = new BranchAccessService(adminScopeResolver);
        driveMapper = new PlacementDriveMapper();
        eligibilityCalculator = new DriveEligibilityCalculator();
        driveService = new PlacementDriveService(
                driveRepository,
                companyRepository,
                studentRepository,
                driveMapper,
                eligibilityCalculator,
                branchAccessService,
                applicationRepository,
                interviewRepository,
                offerRepository,
                eventPublisher,
                Clock.systemDefaultZone()
        );
        superScope = new AdminScope(1L, UserRole.SUPER_ADMIN, null);
        cseBranchScope = new AdminScope(2L, UserRole.BRANCH_ADMIN, DepartmentBranch.CSE);
        csaiBranchScope = new AdminScope(3L, UserRole.BRANCH_ADMIN, DepartmentBranch.CSAI);

        User companyUser = new User();
        companyUser.setId(20L);
        companyUser.setEmail("hr@acme.com");
        companyUser.setRole(UserRole.COMPANY);
        companyUser.setEnabled(true);

        verifiedCompany = new Company();
        verifiedCompany.setId(5L);
        verifiedCompany.setUser(companyUser);
        verifiedCompany.setCompanyName("Acme Systems");
        verifiedCompany.setIndustry("Software");
        verifiedCompany.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
    }

    @Test
    void createDrive_succeedsForVerifiedCompanyAndNormalizesLists() {
        PlacementDriveRequest request = buildValidDriveRequest();
        request.setEligibleBranches(List.of("CSE", "cse", " IT "));
        request.setRequiredSkills(List.of("Java", "java", "Spring Boot"));

        when(companyRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(verifiedCompany));
        when(companyRepository.findDetailedById(5L)).thenReturn(Optional.of(verifiedCompany));
        when(driveRepository.save(any(PlacementDrive.class))).thenAnswer(inv -> {
            PlacementDrive d = inv.getArgument(0);
            d.setId(101L);
            return d;
        });

        PlacementDriveResponse response = driveService.createDrive(request);

        InOrder createOrder = inOrder(companyRepository, driveRepository);
        createOrder.verify(companyRepository).findByIdForUpdate(5L);
        createOrder.verify(companyRepository).findDetailedById(5L);
        createOrder.verify(driveRepository).save(any(PlacementDrive.class));

        ArgumentCaptor<PlacementDrive> captor = ArgumentCaptor.forClass(PlacementDrive.class);
        verify(driveRepository).save(captor.capture());

        assertThat(captor.getValue().getEligibleBranches()).containsExactly("CSE", "IT");
        assertThat(captor.getValue().getRequiredSkills()).containsExactly("Java", "Spring Boot");
        assertThat(response.getStatus()).isEqualTo(DriveStatus.DRAFT);
        assertThat(response.getId()).isEqualTo(101L);
    }

    @Test
    void createDrive_rejectsUnverifiedCompany() {
        verifiedCompany.setVerificationStatus(CompanyVerificationStatus.PENDING);
        when(companyRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(verifiedCompany));
        when(companyRepository.findDetailedById(5L)).thenReturn(Optional.of(verifiedCompany));

        assertThatThrownBy(() -> driveService.createDrive(buildValidDriveRequest()))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("verified companies");
    }

    @Test
    void createDrive_rejectsInvalidDatesAndInvalidSalaryAndInvalidInitialStatus() {
        when(companyRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(verifiedCompany));
        when(companyRepository.findDetailedById(5L)).thenReturn(Optional.of(verifiedCompany));

        PlacementDriveRequest badDates = buildValidDriveRequest();
        badDates.setApplicationClosingDate(badDates.getApplicationOpeningDate().minusHours(1));
        assertThatThrownBy(() -> driveService.createDrive(badDates))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("closing date");

        PlacementDriveRequest pastClosing = buildValidDriveRequest();
        pastClosing.setApplicationOpeningDate(LocalDateTime.now().minusDays(5));
        pastClosing.setApplicationClosingDate(LocalDateTime.now().minusDays(1));
        assertThatThrownBy(() -> driveService.createDrive(pastClosing))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("in the future");

        PlacementDriveRequest missingCtc = buildValidDriveRequest();
        missingCtc.setEmploymentType(EmploymentType.FULL_TIME);
        missingCtc.setCtcLpa(null);
        assertThatThrownBy(() -> driveService.createDrive(missingCtc))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("CTC");

        PlacementDriveRequest badStatus = buildValidDriveRequest();
        badStatus.setStatus(DriveStatus.COMPLETED);
        assertThatThrownBy(() -> driveService.createDrive(badStatus))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("DRAFT or OPEN");
    }

    @Test
    void updateDriveStatus_blocksTerminalTransitionsAndExpiredOpening() {
        PlacementDrive drive = new PlacementDrive();
        drive.setId(10L);
        drive.setCompany(verifiedCompany);
        drive.setStatus(DriveStatus.COMPLETED);
        drive.setApplicationOpeningDate(LocalDateTime.now().minusDays(3));
        drive.setApplicationClosingDate(LocalDateTime.now().plusDays(2));

        when(driveRepository.findDetailedById(10L)).thenReturn(Optional.of(drive));

        DriveStatusUpdateRequest openReq = new DriveStatusUpdateRequest();
        openReq.setStatus(DriveStatus.OPEN);

        assertThatThrownBy(() -> driveService.updateDriveStatus(10L, openReq))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("COMPLETED");

        drive.setStatus(DriveStatus.CLOSED);
        drive.setApplicationClosingDate(LocalDateTime.now().minusHours(1));

        assertThatThrownBy(() -> driveService.updateDriveStatus(10L, openReq))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("in the past");
    }

    @Test
    void checkEligibility_rejectsDraftAndCrossBranchDrivesAndEvaluatesOpenDrive() {
        Student student = new Student();
        student.setId(22L);
        student.setVerificationStatus(VerificationStatus.VERIFIED);
        student.setPlacementStatus(PlacementStatus.UNPLACED);
        student.setCgpa(new BigDecimal("8.90"));
        student.setActiveBacklogs(0);
        student.setBranch("CSE");
        student.setGraduationYear(2027);
        student.setSkills(Set.of("Java", "MySQL"));
        when(studentRepository.findDetailedByUserId(77L)).thenReturn(Optional.of(student));

        PlacementDrive drive = new PlacementDrive();
        drive.setId(10L);
        drive.setCompany(verifiedCompany);
        drive.setJobTitle("SDE I");
        drive.setMinCgpa(new BigDecimal("7.50"));
        drive.setMaxActiveBacklogs(0);
        drive.setEligibleBranches(Set.of("CSE"));
        drive.setEligibleGraduationYears(Set.of(2027));
        drive.setRequiredSkills(Set.of("Java"));
        drive.setStatus(DriveStatus.DRAFT);
        drive.setApplicationOpeningDate(LocalDateTime.now().minusHours(1));
        drive.setApplicationClosingDate(LocalDateTime.now().plusDays(5));

        when(driveRepository.findDetailedById(10L)).thenReturn(Optional.of(drive));

        assertThatThrownBy(() -> driveService.checkEligibility(77L, 10L))
                .isInstanceOf(ForbiddenOperationException.class);

        drive.setStatus(DriveStatus.OPEN);
        drive.setEligibleBranches(Set.of("CSAI"));
        assertThatThrownBy(() -> driveService.checkEligibility(77L, 10L))
                .isInstanceOf(ForbiddenOperationException.class);

        drive.setEligibleBranches(Set.of("CSE"));
        DriveEligibilityResponse eligibility = driveService.checkEligibility(77L, 10L);
        assertThat(eligibility.isEligible()).isTrue();
    }

    @Test
    void getOpenDriveByIdForStudent_enforcesOpenWindowVerifiedEnabledCompanyAndAuthoritativeBranch() {
        User itUser = new User();
        itUser.setId(10L);
        itUser.setEmail("student.it27@jecrc.ac.in");
        itUser.setRole(UserRole.STUDENT);
        itUser.setBranch(DepartmentBranch.IT);
        Student itStudent = new Student();
        itStudent.setId(20L);
        itStudent.setUser(itUser);
        itStudent.setBranch("IT");
        when(studentRepository.findDetailedByUserId(10L)).thenReturn(Optional.of(itStudent));

        PlacementDrive openItDrive = new PlacementDrive();
        openItDrive.setId(90L);
        openItDrive.setCompany(verifiedCompany);
        openItDrive.setJobTitle("Platform Engineer");
        openItDrive.setEligibleBranches(Set.of("IT", "CSE"));
        openItDrive.setEligibleGraduationYears(Set.of(2027));
        openItDrive.setRequiredSkills(Set.of("Java"));
        openItDrive.setStatus(DriveStatus.OPEN);
        openItDrive.setApplicationOpeningDate(LocalDateTime.now().minusHours(2));
        openItDrive.setApplicationClosingDate(LocalDateTime.now().plusDays(3));
        when(driveRepository.findDetailedById(90L)).thenReturn(Optional.of(openItDrive));

        PlacementDriveResponse response = driveService.getOpenDriveByIdForStudent(10L, 90L);
        assertThat(response.getId()).isEqualTo(90L);
        assertThat(response.getJobTitle()).isEqualTo("Platform Engineer");

        // Cross-branch drive denied with 403
        openItDrive.setEligibleBranches(Set.of("CSE"));
        assertThatThrownBy(() -> driveService.getOpenDriveByIdForStudent(10L, 90L))
                .isInstanceOf(ForbiddenOperationException.class);

        // Disabled company denied with 403
        openItDrive.setEligibleBranches(Set.of("IT"));
        verifiedCompany.getUser().setEnabled(false);
        assertThatThrownBy(() -> driveService.getOpenDriveByIdForStudent(10L, 90L))
                .isInstanceOf(ForbiddenOperationException.class);
        verifiedCompany.getUser().setEnabled(true);

        // Expired / closed / draft drive denied with 403
        openItDrive.setStatus(DriveStatus.CLOSED);
        assertThatThrownBy(() -> driveService.getOpenDriveByIdForStudent(10L, 90L))
                .isInstanceOf(ForbiddenOperationException.class);

        // Missing drive -> 404, missing profile -> 404
        when(driveRepository.findDetailedById(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> driveService.getOpenDriveByIdForStudent(10L, 404L))
                .isInstanceOf(ResourceNotFoundException.class);
        when(studentRepository.findDetailedByUserId(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> driveService.getOpenDriveByIdForStudent(99L, 90L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void closureScheduler_callsServiceAndHandlesExceptionSafely() {
        PlacementDrive expired1 = new PlacementDrive();
        expired1.setId(501L);
        expired1.setCompany(verifiedCompany);
        expired1.setJobTitle("Backend Engineer");
        expired1.setEligibleBranches(Set.of("CSE"));
        expired1.setStatus(DriveStatus.OPEN);
        expired1.setApplicationClosingDate(LocalDateTime.now().minusMinutes(10));

        PlacementDrive expired2 = new PlacementDrive();
        expired2.setId(502L);
        expired2.setCompany(verifiedCompany);
        expired2.setJobTitle("Data Analyst");
        expired2.setEligibleBranches(Set.of("IT"));
        expired2.setStatus(DriveStatus.OPEN);
        expired2.setApplicationClosingDate(LocalDateTime.now().minusMinutes(5));

        when(driveRepository.findExpiredOpenDriveIds(any(LocalDateTime.class))).thenReturn(List.of(501L, 502L));
        when(driveRepository.lockById(501L)).thenReturn(Optional.of(expired1));
        when(driveRepository.lockById(502L)).thenReturn(Optional.of(expired2));
        when(driveRepository.findDetailedById(501L)).thenReturn(Optional.of(expired1));
        when(driveRepository.findDetailedById(502L)).thenReturn(Optional.of(expired2));
        when(driveRepository.saveAndFlush(any(PlacementDrive.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(driveService.closeExpiredOpenDrives()).isEqualTo(2);
        verify(eventPublisher, times(2)).publishEvent(any(Object.class));

        PlacementDriveService failingService = mock(PlacementDriveService.class);
        when(failingService.closeExpiredOpenDrives()).thenThrow(new RuntimeException("DB timeout"));
        PlacementDriveClosureScheduler scheduler = new PlacementDriveClosureScheduler(failingService);
        scheduler.closeExpiredDrives(); // must catch exception without crashing
        verify(failingService).closeExpiredOpenDrives();
    }

    @Test
    void deleteDrive_throwsWhenNotFound() {
        when(driveRepository.lockById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> driveService.deleteDrive(404L))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(applicationRepository);
    }

    @Test
    void deleteDrive_rejectsWithConflictWhenApplicationsExistAfterLock() {
        PlacementDrive drive = new PlacementDrive();
        drive.setId(55L);
        when(driveRepository.lockById(55L)).thenReturn(Optional.of(drive));
        when(applicationRepository.existsByDriveId(55L)).thenReturn(true);

        assertThatThrownBy(() -> driveService.deleteDrive(55L))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Cannot delete placement drive because applications exist");

        InOrder inOrder = inOrder(driveRepository, applicationRepository);
        inOrder.verify(driveRepository).lockById(55L);
        inOrder.verify(applicationRepository).existsByDriveId(55L);
        verify(driveRepository, never()).delete(any(PlacementDrive.class));
    }

    @Test
    void deleteDrive_deletesAndFlushesWhenNoApplicationsExist() {
        PlacementDrive drive = new PlacementDrive();
        drive.setId(55L);
        when(driveRepository.lockById(55L)).thenReturn(Optional.of(drive));
        when(applicationRepository.existsByDriveId(55L)).thenReturn(false);

        driveService.deleteDrive(55L);

        InOrder inOrder = inOrder(driveRepository, applicationRepository);
        inOrder.verify(driveRepository).lockById(55L);
        inOrder.verify(applicationRepository).existsByDriveId(55L);
        inOrder.verify(driveRepository).delete(drive);
        inOrder.verify(driveRepository).flush();
    }

    @Test
    void createDrive_acceptsAllEightOfficialBranchesAndKeepsCseCsaiIndependent() {
        PlacementDriveRequest request = buildValidDriveRequest();
        request.setEligibleBranches(List.of("cse", "IT", "csai", "ME", "CE", "EE", "aids", "ECE", "CSE"));
        when(companyRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(verifiedCompany));
        when(companyRepository.findDetailedById(5L)).thenReturn(Optional.of(verifiedCompany));
        when(driveRepository.save(any(PlacementDrive.class))).thenAnswer(inv -> {
            PlacementDrive d = inv.getArgument(0);
            d.setId(102L);
            return d;
        });

        PlacementDriveResponse response = driveService.createDrive(request);
        assertThat(response.getEligibleBranches())
                .containsExactly("CSE", "IT", "CSAI", "ME", "CE", "EE", "AIDS", "ECE");
        assertThat(response.getEligibleBranches()).contains("CSE", "CSAI");
    }

    @Test
    void createDrive_rejectsAiAndUnsupportedBranchCodes() {
        when(companyRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(verifiedCompany));
        when(companyRepository.findDetailedById(5L)).thenReturn(Optional.of(verifiedCompany));

        PlacementDriveRequest aiRequest = buildValidDriveRequest();
        aiRequest.setEligibleBranches(List.of("AI"));
        assertThatThrownBy(() -> driveService.createDrive(aiRequest))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported branch code 'AI'");

        PlacementDriveRequest invalidRequest = buildValidDriveRequest();
        invalidRequest.setEligibleBranches(List.of("CSE", "BIOTECH"));
        assertThatThrownBy(() -> driveService.createDrive(invalidRequest))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported branch code 'BIOTECH'");
    }

    @Test
    void createAndOpenDrive_rejectsDisabledVerifiedCompanyAccount() {
        verifiedCompany.getUser().setEnabled(false);
        when(companyRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(verifiedCompany));
        when(companyRepository.findDetailedById(5L)).thenReturn(Optional.of(verifiedCompany));

        assertThatThrownBy(() -> driveService.createDrive(buildValidDriveRequest()))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Disabled company accounts");

        PlacementDrive draftDrive = new PlacementDrive();
        draftDrive.setId(55L);
        draftDrive.setCompany(verifiedCompany);
        draftDrive.setStatus(DriveStatus.DRAFT);
        draftDrive.setApplicationOpeningDate(LocalDateTime.now().minusHours(1));
        draftDrive.setApplicationClosingDate(LocalDateTime.now().plusDays(5));
        when(driveRepository.findDetailedById(55L)).thenReturn(Optional.of(draftDrive));

        DriveStatusUpdateRequest openReq = new DriveStatusUpdateRequest();
        openReq.setStatus(DriveStatus.OPEN);

        assertThatThrownBy(() -> driveService.updateDriveStatus(55L, openReq))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Disabled company accounts");
    }

    @Test
    void updateDrive_locksTargetCompanyBeforeReloadingAndThrowsWhenMissing() {
        PlacementDrive existingDrive = new PlacementDrive();
        existingDrive.setId(55L);
        existingDrive.setCompany(verifiedCompany);
        existingDrive.setStatus(DriveStatus.DRAFT);
        existingDrive.setApplicationOpeningDate(LocalDateTime.now().minusHours(1));
        existingDrive.setApplicationClosingDate(LocalDateTime.now().plusDays(5));

        when(driveRepository.findDetailedById(55L)).thenReturn(Optional.of(existingDrive));
        when(companyRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(verifiedCompany));
        when(companyRepository.findDetailedById(5L)).thenReturn(Optional.of(verifiedCompany));
        when(driveRepository.save(any(PlacementDrive.class))).thenAnswer(inv -> inv.getArgument(0));

        PlacementDriveRequest updateReq = buildValidDriveRequest();
        driveService.updateDrive(55L, updateReq);

        InOrder updateOrder = inOrder(companyRepository, driveRepository);
        updateOrder.verify(companyRepository).findByIdForUpdate(5L);
        updateOrder.verify(companyRepository).findDetailedById(5L);
        updateOrder.verify(driveRepository).save(existingDrive);

        PlacementDriveRequest missingCompanyReq = buildValidDriveRequest();
        missingCompanyReq.setCompanyId(404L);
        when(companyRepository.findByIdForUpdate(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> driveService.updateDrive(55L, missingCompanyReq))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("404");
        verify(companyRepository, never()).findDetailedById(404L);
    }

    @Test
    void listDrivesAndOpenDrives_validateAllPermittedMultipleAndDisallowedSorts() {
        when(adminScopeResolver.resolveForUser(1L)).thenReturn(superScope);
        User itStudentUser = new User();
        itStudentUser.setId(10L);
        itStudentUser.setEmail("student.it27@jecrc.ac.in");
        itStudentUser.setRole(UserRole.STUDENT);
        itStudentUser.setBranch(DepartmentBranch.IT);
        Student itStudent = new Student();
        itStudent.setId(20L);
        itStudent.setUser(itStudentUser);
        itStudent.setBranch("IT");
        when(studentRepository.findDetailedByUserId(10L)).thenReturn(Optional.of(itStudent));
        when(driveRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        // Every permitted admin sort field succeeds
        for (String prop : PlacementDriveService.ALLOWED_ADMIN_SORT_PROPERTIES) {
            Pageable pageable = PageRequest.of(0, 10, Sort.by(Sort.Order.desc(prop)));
            assertThat(driveService.listDrivesForAdmin(1L, null, null, null, null, null, null, null, null, pageable)
                    .getContent()).isEmpty();
        }

        // Every permitted open sort field succeeds
        for (String prop : PlacementDriveService.ALLOWED_OPEN_SORT_PROPERTIES) {
            Pageable pageable = PageRequest.of(0, 10, Sort.by(Sort.Order.asc(prop)));
            assertThat(driveService.listOpenDrivesForStudent(10L, null, null, null, null, null, pageable)
                    .getContent()).isEmpty();
        }

        // Multiple sort parameters succeed
        Pageable multiSort = PageRequest.of(
                1, 20, Sort.by(Sort.Order.desc("ctcLpa"), Sort.Order.asc("applicationClosingDate"))
        );
        driveService.listDrivesForAdmin(1L, 5L, DriveStatus.OPEN, null, null, "CSE", 2027, null, "engineer", multiSort);
        driveService.listOpenDrivesForStudent(10L, WorkMode.HYBRID, EmploymentType.FULL_TIME, "IT", 2027, "cloud", multiSort);

        // Invalid & sensitive nested sort properties are rejected with 400
        for (String badProp : List.of("[\"string\"]", "company.user.password", "company.user.email", "unknownField")) {
            Pageable badPageable = PageRequest.of(0, 10, Sort.by(badProp));
            assertThatThrownBy(() -> driveService.listDrivesForAdmin(1L, null, null, null, null, null, null, null, null, badPageable))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Unsupported sort field");
            assertThatThrownBy(() -> driveService.listOpenDrivesForStudent(10L, null, null, null, null, null, badPageable))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessageContaining("Unsupported sort field");
        }
    }

    @Test
    void listOpenDrivesForStudent_enforcesAuthoritativeBranchAndFailsClosed() {
        User itUser = new User();
        itUser.setId(10L);
        itUser.setEmail("aarav.it27@jecrc.ac.in");
        itUser.setRole(UserRole.STUDENT);
        itUser.setBranch(DepartmentBranch.IT);
        Student itStudent = new Student();
        itStudent.setId(20L);
        itStudent.setUser(itUser);
        itStudent.setBranch("CSE"); // stale profile value must be overridden by User.branch=IT
        when(studentRepository.findDetailedByUserId(10L)).thenReturn(Optional.of(itStudent));

        Pageable pageable = PageRequest.of(0, 10);
        when(driveRepository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of()));

        // Same-branch and omitted branch succeed
        assertThat(driveService.listOpenDrivesForStudent(10L, null, null, null, null, null, pageable)
                .getContent()).isEmpty();
        assertThat(driveService.listOpenDrivesForStudent(10L, null, null, "it", null, null, pageable)
                .getContent()).isEmpty();

        // Cross-branch or invalid requested branch fails closed with 403 before querying
        assertThatThrownBy(() -> driveService.listOpenDrivesForStudent(10L, null, null, "CSE", null, null, pageable))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> driveService.listOpenDrivesForStudent(10L, null, null, "CSAI", null, null, pageable))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> driveService.listOpenDrivesForStudent(10L, null, null, "AI", null, null, pageable))
                .isInstanceOf(ForbiddenOperationException.class);

        // Missing student profile fails closed with 404
        when(studentRepository.findDetailedByUserId(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> driveService.listOpenDrivesForStudent(99L, null, null, null, null, null, pageable))
                .isInstanceOf(ResourceNotFoundException.class);

        // Student with missing or invalid branch fails closed with 403
        User noBranchUser = new User();
        noBranchUser.setId(88L);
        noBranchUser.setEmail("legacy@college.edu");
        noBranchUser.setRole(UserRole.STUDENT);
        noBranchUser.setBranch(null);
        Student noBranchStudent = new Student();
        noBranchStudent.setId(30L);
        noBranchStudent.setUser(noBranchUser);
        noBranchStudent.setBranch("AI");
        when(studentRepository.findDetailedByUserId(88L)).thenReturn(Optional.of(noBranchStudent));

        assertThatThrownBy(() -> driveService.listOpenDrivesForStudent(88L, null, null, null, null, null, pageable))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void listAndGetDrivesForBranchAdmin_enforcesAssignedBranchAndRejectsCrossBranchAndEmpty() {
        when(adminScopeResolver.resolveForUser(1L)).thenReturn(superScope);
        when(adminScopeResolver.resolveForUser(2L)).thenReturn(cseBranchScope);
        when(adminScopeResolver.resolveForUser(3L)).thenReturn(csaiBranchScope);

        Pageable pageable = PageRequest.of(0, 10);
        when(driveRepository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of()));

        // Cross-branch list filter rejected with 403
        assertThatThrownBy(() -> driveService.listDrivesForAdmin(2L, null, null, null, null, "CSAI", null, null, null, pageable))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> driveService.listDrivesForAdmin(3L, null, null, null, null, "CSE", null, null, null, pageable))
                .isInstanceOf(ForbiddenOperationException.class);

        // Same-branch or blank list filter succeeds
        assertThat(driveService.listDrivesForAdmin(2L, null, null, null, null, null, null, null, null, pageable)
                .getContent()).isEmpty();
        assertThat(driveService.listDrivesForAdmin(2L, null, null, null, null, "cse", null, null, null, pageable)
                .getContent()).isEmpty();

        PlacementDrive cseDrive = new PlacementDrive();
        cseDrive.setId(81L);
        cseDrive.setCompany(verifiedCompany);
        cseDrive.setJobTitle("Core CSE Role");
        cseDrive.setEligibleBranches(Set.of("CSE"));
        cseDrive.setStatus(DriveStatus.OPEN);
        cseDrive.setApplicationOpeningDate(LocalDateTime.now().minusHours(1));
        cseDrive.setApplicationClosingDate(LocalDateTime.now().plusDays(5));

        PlacementDrive emptyBranchDrive = new PlacementDrive();
        emptyBranchDrive.setId(82L);
        emptyBranchDrive.setCompany(verifiedCompany);
        emptyBranchDrive.setJobTitle("Legacy Empty Drive");
        emptyBranchDrive.setEligibleBranches(Set.of());
        emptyBranchDrive.setStatus(DriveStatus.DRAFT);

        when(driveRepository.findDetailedById(81L)).thenReturn(Optional.of(cseDrive));
        when(driveRepository.findDetailedById(82L)).thenReturn(Optional.of(emptyBranchDrive));

        // SUPER_ADMIN and CSE BRANCH_ADMIN can read CSE drive; CSAI BRANCH_ADMIN cannot (independent branch)
        assertThat(driveService.getDriveById(1L, 81L).getJobTitle()).isEqualTo("Core CSE Role");
        assertThat(driveService.getDriveById(2L, 81L).getJobTitle()).isEqualTo("Core CSE Role");
        assertThatThrownBy(() -> driveService.getDriveById(3L, 81L))
                .isInstanceOf(ForbiddenOperationException.class);

        // BRANCH_ADMIN cannot access drive with empty eligibleBranches, while SUPER_ADMIN can
        assertThat(driveService.getDriveById(1L, 82L).getJobTitle()).isEqualTo("Legacy Empty Drive");
        assertThatThrownBy(() -> driveService.getDriveById(2L, 82L))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    private PlacementDriveRequest buildValidDriveRequest() {
        PlacementDriveRequest request = new PlacementDriveRequest();
        request.setCompanyId(5L);
        request.setJobTitle("Software Development Engineer");
        request.setJobDescription("Build scalable backend microservices using Java 21 and Spring Boot.");
        request.setJobLocation("Bengaluru");
        request.setWorkMode(WorkMode.HYBRID);
        request.setEmploymentType(EmploymentType.FULL_TIME);
        request.setCtcLpa(new BigDecimal("14.50"));
        request.setSalaryDetails("12 LPA Fixed + 2.5 LPA Variable");
        request.setMinCgpa(new BigDecimal("7.50"));
        request.setMaxActiveBacklogs(0);
        request.setEligibleBranches(List.of("CSE", "IT"));
        request.setEligibleGraduationYears(List.of(2027));
        request.setRequiredSkills(List.of("Java", "Spring Boot"));
        request.setVacancies(12);
        request.setApplicationOpeningDate(LocalDateTime.now().minusHours(1));
        request.setApplicationClosingDate(LocalDateTime.now().plusDays(10));
        request.setSelectionProcess("Online Assessment -> Technical Round 1 -> HR Round");
        return request;
    }
}
