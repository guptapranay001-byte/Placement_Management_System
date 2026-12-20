package com.placement.student;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.dto.VerifyEmailRequest;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.student.dto.*;
import com.placement.student.entity.Gender;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.VerificationStatus;
import com.placement.support.CapturingTestMailSender;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StudentModuleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CapturingTestMailSender capturingTestMailSender;

    @Test
    void fullStudentLifecycleAndAdminVerification_succeedsEndToEnd() throws Exception {
        // 1. Register student via Phase 1 Auth endpoint
        RegisterRequest registerReq = new RegisterRequest();
        registerReq.setFullName("Ishita Verma");
        registerReq.setEmail("ishita.verma.cse27@jecrc.ac.in");
        registerReq.setPassword("StudentPass@123");
        registerReq.setRole(UserRole.STUDENT);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.verificationRequired").value(true));

        VerifyEmailRequest otpVerifyReq = new VerifyEmailRequest();
        otpVerifyReq.setEmail("ishita.verma.cse27@jecrc.ac.in");
        otpVerifyReq.setOtp(capturingTestMailSender.getLatestOtpFor("ishita.verma.cse27@jecrc.ac.in"));
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(otpVerifyReq)))
                .andExpect(status().isOk());

        LoginRequest loginStudentReq = new LoginRequest();
        loginStudentReq.setEmail("ishita.verma.cse27@jecrc.ac.in");
        loginStudentReq.setPassword("StudentPass@123");
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginStudentReq)))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode registerJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String studentToken = registerJson.path("data").path("accessToken").asText();

        // 2. Create student profile (spoofed branch IT must be silently overwritten to CSE from User.branch)
        StudentProfileRequest createProfileReq = buildFullProfileRequest("23BCON321", new BigDecimal("8.80"));
        createProfileReq.getAcademicDetails().setBranch("IT");
        MvcResult createRes = mockMvc.perform(post("/api/v1/students/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createProfileReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.academicDetails.collegeName").value("JECRC Foundation"))
                .andExpect(jsonPath("$.data.academicDetails.branch").value("CSE"))
                .andExpect(jsonPath("$.data.academicDetails.enrollmentNumber").value("23BCON321"))
                .andExpect(jsonPath("$.data.profileCompletion.completionPercentage").value(100))
                .andExpect(jsonPath("$.data.verificationStatus").value("PENDING"))
                .andReturn();

        long studentId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // 3. Student retrieves profile & completion
        mockMvc.perform(get("/api/v1/students/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("ishita.verma.cse27@jecrc.ac.in"));

        mockMvc.perform(get("/api/v1/students/me/completion")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.complete").value(true));

        // 4. Student patches skills
        UpdateSkillsRequest skillsRequest = new UpdateSkillsRequest();
        skillsRequest.setSkills(List.of("Java", "Spring Boot", "React"));
        mockMvc.perform(patch("/api/v1/students/me/skills")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(skillsRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.skills.length()").value(3));

        // 5. Seed Admin & authenticate
        User admin = new User();
        admin.setFullName("Placement Officer");
        admin.setEmail("tpo@college.edu");
        admin.setPassword(passwordEncoder.encode("AdminPass@123"));
        admin.setRole(UserRole.SUPER_ADMIN);
        admin.setEnabled(true);
        userRepository.save(admin);

        LoginRequest adminLogin = new LoginRequest();
        adminLogin.setEmail("tpo@college.edu");
        adminLogin.setPassword("AdminPass@123");

        MvcResult adminLoginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminLogin)))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = objectMapper.readTree(adminLoginRes.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();

        // 6. Admin searches, verifies, and updates placement status
        mockMvc.perform(get("/api/v1/students")
                        .param("branch", "CSE")
                        .param("minCgpa", "8.50")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        StudentVerificationRequest verifyReq = new StudentVerificationRequest();
        verifyReq.setVerificationStatus(VerificationStatus.VERIFIED);
        verifyReq.setVerificationRemarks("All academic certificates verified");
        mockMvc.perform(patch("/api/v1/students/{id}/verification", studentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"));

        StudentPlacementStatusRequest placementReq = new StudentPlacementStatusRequest();
        placementReq.setPlacementStatus(PlacementStatus.PLACED);
        mockMvc.perform(patch("/api/v1/students/{id}/placement-status", studentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(placementReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.placementStatus").value("PLACED"));

        // 7. Student modifies protected CGPA -> automatically resets verification to PENDING
        StudentProfileRequest updatedAcademic = buildFullProfileRequest("23BCON321", new BigDecimal("9.15"));
        mockMvc.perform(put("/api/v1/students/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updatedAcademic)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("PENDING"));
    }

    private StudentProfileRequest buildFullProfileRequest(String enrollment, BigDecimal cgpa) {
        PersonalInfoDto personal = new PersonalInfoDto();
        personal.setPhone("+91 9876543210");
        personal.setDateOfBirth(LocalDate.of(2005, 8, 20));
        personal.setGender(Gender.FEMALE);
        personal.setAddress("Hostel Block B");
        personal.setCity("Jaipur");
        personal.setState("Rajasthan");
        personal.setPincode("302022");
        personal.setLinkedinUrl("https://linkedin.com/in/ishita");

        AcademicDetailsDto academic = new AcademicDetailsDto();
        academic.setCollegeName("JECRC University");
        academic.setCourse("B.Tech");
        academic.setBranch("CSE");
        academic.setEnrollmentNumber(enrollment);
        academic.setCurrentSemester(7);
        academic.setGraduationYear(2027);
        academic.setCgpa(cgpa);
        academic.setActiveBacklogs(0);
        academic.setTotalBacklogs(0);

        EducationDetailsDto education = new EducationDetailsDto();
        education.setTenthSchool("St. Xavier School");
        education.setTenthBoard("CBSE");
        education.setTenthPassingYear(2021);
        education.setTenthPercentage(new BigDecimal("95.00"));
        education.setTwelfthSchool("St. Xavier School");
        education.setTwelfthBoard("CBSE");
        education.setTwelfthPassingYear(2023);
        education.setTwelfthPercentage(new BigDecimal("92.40"));

        CertificationDto cert = new CertificationDto();
        cert.setTitle("AWS Cloud Practitioner");
        cert.setIssuingOrganization("Amazon Web Services");
        cert.setIssueDate(LocalDate.of(2025, 1, 15));

        StudentProfileRequest request = new StudentProfileRequest();
        request.setPersonalInfo(personal);
        request.setAcademicDetails(academic);
        request.setEducationDetails(education);
        request.setSkills(List.of("Java", "MySQL"));
        request.setCertifications(List.of(cert));
        return request;
    }
}
