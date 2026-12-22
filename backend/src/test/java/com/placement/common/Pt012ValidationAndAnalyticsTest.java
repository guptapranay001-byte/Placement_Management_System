package com.placement.common;

import com.placement.admin.dto.UpdateBranchAdminRequest;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.ResendOtpRequest;
import com.placement.auth.dto.VerifyEmailRequest;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.UserRole;
import com.placement.common.exception.BadRequestException;
import com.placement.dashboard.dto.AnalyticsFilter;
import com.placement.dashboard.dto.PlacementAnalyticsResponse;
import com.placement.dashboard.repository.AnalyticsQueryRepository;
import com.placement.dashboard.service.AnalyticsService;
import com.placement.security.AdminScope;
import com.placement.security.AdminScopeResolver;
import com.placement.security.BranchAccessService;
import com.placement.student.dto.AcademicDetailsDto;
import com.placement.student.dto.CertificationDto;
import com.placement.student.dto.StudentProfileRequest;
import com.placement.student.dto.UpdateCertificationsRequest;
import com.placement.student.dto.UpdateSkillsRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class Pt012ValidationAndAnalyticsTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @Mock
    private AnalyticsQueryRepository analyticsQueryRepository;
    @Mock
    private AdminScopeResolver adminScopeResolver;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void tearDownValidator() {
        if (validatorFactory != null) {
            validatorFactory.close();
        }
    }

    @Test
    void analyticsService_rejectsInvalidAndAiBranch_andAcceptsOfficialBranches() {
        AnalyticsService service = new AnalyticsService(analyticsQueryRepository, new BranchAccessService(adminScopeResolver));
        when(adminScopeResolver.resolveForUser(1L))
                .thenReturn(new AdminScope(1L, UserRole.SUPER_ADMIN, null));
        when(analyticsQueryRepository.fetchPlacementGroupedByBranch(any())).thenReturn(List.of());
        when(analyticsQueryRepository.fetchPlacementGroupedByGraduationYear(any())).thenReturn(List.of());

        for (String validCode : List.of("cse", "IT", "CSAI", "ME", "CE", "EE", "AIDS", "ECE")) {
            PlacementAnalyticsResponse response = service.getPlacementAnalytics(
                    1L, new AnalyticsFilter(null, validCode, null, null, null, null)
            );
            assertThat(response).isNotNull();
        }

        assertThatThrownBy(() -> service.getPlacementAnalytics(
                1L, new AnalyticsFilter(null, "AI", null, null, null, null)
        )).isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> service.getPlacementAnalytics(
                1L, new AnalyticsFilter(null, "INVALID_BRANCH", null, null, null, null)
        )).isInstanceOf(BadRequestException.class);
    }

    @Test
    void authDtos_rejectEmailExceeding255AndOversizedLoginPassword() {
        String longEmail = "a".repeat(250) + "@b.com";

        LoginRequest login = new LoginRequest();
        login.setEmail(longEmail);
        login.setPassword("p".repeat(73));
        Set<ConstraintViolation<LoginRequest>> loginViolations = validator.validate(login);
        assertThat(loginViolations)
                .extracting(v -> v.getPropertyPath().toString())
                .contains("email", "password");

        VerifyEmailRequest verify = new VerifyEmailRequest();
        verify.setEmail(longEmail);
        verify.setOtp("123456");
        assertThat(validator.validate(verify))
                .extracting(v -> v.getPropertyPath().toString())
                .contains("email");

        ResendOtpRequest resend = new ResendOtpRequest();
        resend.setEmail(longEmail);
        assertThat(validator.validate(resend))
                .extracting(v -> v.getPropertyPath().toString())
                .contains("email");
    }

    @Test
    void studentProfileAndSubRequests_rejectOversizedSkillsAndCertifications() {
        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName("JECRC Foundation");
        academic.setCourse("B.Tech");
        academic.setEnrollmentNumber("23EJCCS001");
        academic.setCurrentSemester(6);
        academic.setGraduationYear(2027);
        academic.setCgpa(new BigDecimal("8.50"));
        academic.setActiveBacklogs(0);

        List<String> tooManySkills = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            tooManySkills.add("Skill " + i);
        }

        List<CertificationDto> tooManyCerts = new ArrayList<>();
        for (int i = 0; i < 31; i++) {
            CertificationDto cert = new CertificationDto();
            cert.setTitle("Cert " + i);
            cert.setIssuingOrganization("Org " + i);
            tooManyCerts.add(cert);
        }

        StudentProfileRequest profile = new StudentProfileRequest();
        profile.setAcademicDetails(academic);
        profile.setSkills(tooManySkills);
        profile.setCertifications(tooManyCerts);
        assertThat(validator.validate(profile))
                .extracting(v -> v.getPropertyPath().toString())
                .contains("skills", "certifications");

        UpdateSkillsRequest skillsReq = new UpdateSkillsRequest();
        skillsReq.setSkills(tooManySkills);
        assertThat(validator.validate(skillsReq))
                .extracting(v -> v.getPropertyPath().toString())
                .contains("skills");

        UpdateCertificationsRequest certsReq = new UpdateCertificationsRequest();
        certsReq.setCertifications(tooManyCerts);
        assertThat(validator.validate(certsReq))
                .extracting(v -> v.getPropertyPath().toString())
                .contains("certifications");

        profile.setSkills(tooManySkills.subList(0, 50));
        profile.setCertifications(tooManyCerts.subList(0, 30));
        assertThat(validator.validate(profile)).isEmpty();
    }

    @Test
    void updateBranchAdminRequest_rejectsWhitespaceOnlyPassword_andAllowsNullOrSpaceContainingPassword() {
        UpdateBranchAdminRequest req = new UpdateBranchAdminRequest();
        req.setFullName("IT Branch Admin");
        req.setEmail("admin.it@jecrc.ac.in");
        req.setBranch(DepartmentBranch.IT);

        // Optional null password allowed
        req.setPassword(null);
        assertThat(validator.validate(req)).isEmpty();

        // Whitespace-only 8+ spaces rejected
        req.setPassword("        ");
        assertThat(validator.validate(req))
                .extracting(v -> v.getPropertyPath().toString())
                .contains("password");

        // Legitimate password containing spaces accepted
        req.setPassword("Safe Pass 2026");
        assertThat(validator.validate(req)).isEmpty();
    }
}
