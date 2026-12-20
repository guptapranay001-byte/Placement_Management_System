package com.placement.placement.service;

import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.company.repository.CompanyRepository;
import com.placement.placement.dto.*;
import com.placement.placement.entity.*;
import com.placement.placement.repository.PlacementDriveRepository;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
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

    private PlacementDriveMapper driveMapper;
    private DriveEligibilityCalculator eligibilityCalculator;
    private PlacementDriveService driveService;
    private Company verifiedCompany;

    @BeforeEach
    void setUp() {
        driveMapper = new PlacementDriveMapper();
        eligibilityCalculator = new DriveEligibilityCalculator();
        driveService = new PlacementDriveService(
                driveRepository, companyRepository, studentRepository, driveMapper, eligibilityCalculator
        );

        verifiedCompany = new Company();
        verifiedCompany.setId(5L);
        verifiedCompany.setCompanyName("Acme Systems");
        verifiedCompany.setIndustry("Software");
        verifiedCompany.setVerificationStatus(CompanyVerificationStatus.VERIFIED);
    }

    @Test
    void createDrive_succeedsForVerifiedCompanyAndNormalizesLists() {
        PlacementDriveRequest request = buildValidDriveRequest();
        request.setEligibleBranches(List.of("CSE", "cse", " IT "));
        request.setRequiredSkills(List.of("Java", "java", "Spring Boot"));

        when(companyRepository.findDetailedById(5L)).thenReturn(Optional.of(verifiedCompany));
        when(driveRepository.save(any(PlacementDrive.class))).thenAnswer(inv -> {
            PlacementDrive d = inv.getArgument(0);
            d.setId(101L);
            return d;
        });

        PlacementDriveResponse response = driveService.createDrive(request);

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
        when(companyRepository.findDetailedById(5L)).thenReturn(Optional.of(verifiedCompany));

        assertThatThrownBy(() -> driveService.createDrive(buildValidDriveRequest()))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("verified companies");
    }

    @Test
    void createDrive_rejectsInvalidDatesAndInvalidSalaryAndInvalidInitialStatus() {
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
    void checkEligibility_rejectsDraftDriveAndEvaluatesOpenDrive() {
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

        DriveEligibilityResponse eligibility = driveService.checkEligibility(77L, 10L);
        assertThat(eligibility.isEligible()).isTrue();
    }

    @Test
    void deleteDrive_throwsWhenNotFound() {
        when(driveRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> driveService.deleteDrive(404L))
                .isInstanceOf(ResourceNotFoundException.class);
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
