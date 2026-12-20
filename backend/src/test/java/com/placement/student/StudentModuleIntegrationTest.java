package com.placement.student;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.placement.auth.dto.LoginPortal;
import com.placement.auth.dto.LoginRequest;
import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.dto.VerifyEmailRequest;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.repository.UserRepository;
import com.placement.student.dto.*;
import com.placement.student.entity.Gender;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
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

    @Autowired
    private StudentRepository studentRepository;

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

    @Test
    void branchWiseStudentManagement_enforcesIsolationForBranchAdminsAndFullAccessForSuperAdmin() throws Exception {
        // Seed SUPER_ADMIN, IT BRANCH_ADMIN, and CSE BRANCH_ADMIN
        User superAdmin = saveUser("Chief TPO", "chief.tpo@jecrc.ac.in", UserRole.SUPER_ADMIN, null, null);
        User itAdmin = saveUser("IT Coordinator", "it.coord@jecrc.ac.in", UserRole.BRANCH_ADMIN,
                Institution.JECRC_FOUNDATION, DepartmentBranch.IT);
        User cseAdmin = saveUser("CSE Coordinator", "cse.coord@jecrc.ac.in", UserRole.BRANCH_ADMIN,
                Institution.JECRC_FOUNDATION, DepartmentBranch.CSE);

        // Seed IT and CSE STUDENT accounts + profiles
        User itStudentUser1 = saveUser("Riya IT", "riya.it27@jecrc.ac.in", UserRole.STUDENT,
                Institution.JECRC_FOUNDATION, DepartmentBranch.IT);
        User itStudentUser2 = saveUser("Aarav IT", "aarav.it27@jecrc.ac.in", UserRole.STUDENT,
                Institution.JECRC_FOUNDATION, DepartmentBranch.IT);
        User unprofiledItUser = saveUser("Unprofiled IT", "new.it27@jecrc.ac.in", UserRole.STUDENT,
                Institution.JECRC_FOUNDATION, DepartmentBranch.IT);

        User cseStudentUser1 = saveUser("Karan CSE", "karan.cse27@jecrc.ac.in", UserRole.STUDENT,
                Institution.JECRC_FOUNDATION, DepartmentBranch.CSE);
        User unprofiledCseUser = saveUser("Unprofiled CSE", "new.cse27@jecrc.ac.in", UserRole.STUDENT,
                Institution.JECRC_FOUNDATION, DepartmentBranch.CSE);

        Student itStudent1 = saveStudentProfile(itStudentUser1, "IT", "23EJIT001", new BigDecimal("8.90"));
        saveStudentProfile(itStudentUser2, "IT", "23EJIT002", new BigDecimal("8.10"));
        Student cseStudent1 = saveStudentProfile(cseStudentUser1, "CSE", "23EJCSE001", new BigDecimal("9.20"));

        String superToken = loginAdmin(superAdmin.getEmail(), "AdminPass@123");
        String itToken = loginAdmin(itAdmin.getEmail(), "AdminPass@123");
        String cseToken = loginAdmin(cseAdmin.getEmail(), "AdminPass@123");

        // 1. SUPER_ADMIN lists all branches and filters cleanly; invalid branch returns 400
        mockMvc.perform(get("/api/v1/students")
                        .param("sort", "cgpa,desc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.content[0].branch").value("CSE"));

        mockMvc.perform(get("/api/v1/students")
                        .param("branch", "it")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));

        mockMvc.perform(get("/api/v1/students")
                        .param("branch", "BIOTECH")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isBadRequest());

        // Valid sort passes, invalid or sensitive sort returns 400
        mockMvc.perform(get("/api/v1/students")
                        .param("sort", "updatedAt,desc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/students")
                        .param("sort", "[\"string\"]")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itToken))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/students")
                        .param("sort", "user.password,asc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isBadRequest());

        // 2. BRANCH_ADMIN automatically restricted to assigned branch; cross-branch query blocked (403)
        mockMvc.perform(get("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].branch").value("IT"))
                .andExpect(jsonPath("$.data.content[1].branch").value("IT"));

        mockMvc.perform(get("/api/v1/students")
                        .param("branch", "CSE")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/students")
                        .param("branch", "IT")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + cseToken))
                .andExpect(status().isForbidden());

        // 3. BRANCH_ADMIN cannot read, edit, verify, or update placement status of another branch's student
        mockMvc.perform(get("/api/v1/students/{id}", cseStudent1.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itToken))
                .andExpect(status().isForbidden());

        StudentProfileRequest spoofUpdate = buildFullProfileRequest("23EJCSE001", new BigDecimal("9.50"));
        spoofUpdate.getAcademicDetails().setBranch("IT");
        mockMvc.perform(put("/api/v1/students/{id}", cseStudent1.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(spoofUpdate)))
                .andExpect(status().isForbidden());

        StudentVerificationRequest verifyReq = new StudentVerificationRequest();
        verifyReq.setVerificationStatus(VerificationStatus.VERIFIED);
        mockMvc.perform(patch("/api/v1/students/{id}/verification", cseStudent1.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isForbidden());

        StudentPlacementStatusRequest placementReq = new StudentPlacementStatusRequest();
        placementReq.setPlacementStatus(PlacementStatus.PLACED);
        mockMvc.perform(patch("/api/v1/students/{id}/placement-status", cseStudent1.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(placementReq)))
                .andExpect(status().isForbidden());

        // 4. BRANCH_ADMIN cannot create student profile for another branch's user even with spoofed branch
        AdminCreateStudentRequest crossBranchCreate = new AdminCreateStudentRequest();
        crossBranchCreate.setUserId(unprofiledCseUser.getId());
        crossBranchCreate.setAcademicDetails(buildFullProfileRequest("23EJCSE002", new BigDecimal("8.70")).getAcademicDetails());
        crossBranchCreate.getAcademicDetails().setBranch("IT");
        mockMvc.perform(post("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(crossBranchCreate)))
                .andExpect(status().isForbidden());

        // 5. BRANCH_ADMIN manages own branch cleanly & authoritative branch cannot be spoofed
        AdminCreateStudentRequest sameBranchCreate = new AdminCreateStudentRequest();
        sameBranchCreate.setUserId(unprofiledItUser.getId());
        sameBranchCreate.setAcademicDetails(buildFullProfileRequest("23EJIT003", new BigDecimal("8.40")).getAcademicDetails());
        sameBranchCreate.getAcademicDetails().setCollegeName("Fake College");
        sameBranchCreate.getAcademicDetails().setBranch("CSE");

        mockMvc.perform(post("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sameBranchCreate)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.academicDetails.collegeName").value("JECRC Foundation"))
                .andExpect(jsonPath("$.data.academicDetails.branch").value("IT"));

        mockMvc.perform(get("/api/v1/students/{id}", itStudent1.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.academicDetails.branch").value("IT"));

        StudentProfileRequest ownBranchUpdate = buildFullProfileRequest("23EJIT001", new BigDecimal("9.05"));
        ownBranchUpdate.getAcademicDetails().setBranch("ME"); // must be overwritten back to IT
        mockMvc.perform(put("/api/v1/students/{id}", itStudent1.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ownBranchUpdate)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.academicDetails.branch").value("IT"));

        mockMvc.perform(patch("/api/v1/students/{id}/verification", itStudent1.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"));

        mockMvc.perform(patch("/api/v1/students/{id}/placement-status", itStudent1.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(placementReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.placementStatus").value("PLACED"));

        // 6. BRANCH_ADMIN cannot delete students; SUPER_ADMIN can
        mockMvc.perform(delete("/api/v1/students/{id}", itStudent1.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itToken))
                .andExpect(status().isForbidden());

        // 7. Reassigning BRANCH_ADMIN's DB branch immediately updates scope for same JWT
        itAdmin.setBranch(DepartmentBranch.CSE);
        userRepository.save(itAdmin);

        mockMvc.perform(get("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].branch").value("CSE"));

        mockMvc.perform(get("/api/v1/students/{id}", itStudent1.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/students/{id}", itStudent1.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk());
    }

    @Test
    void allEightBranches_enforceIndependentBranchAdminIsolationIncludingCseCsaiAndAids() throws Exception {
        User superAdmin = saveUser("Chief TPO", "chief.eight@jecrc.ac.in", UserRole.SUPER_ADMIN, null, null);
        String superToken = loginAdmin(superAdmin.getEmail(), "AdminPass@123");

        java.util.Map<DepartmentBranch, String> branchAdminTokens = new java.util.EnumMap<>(DepartmentBranch.class);
        java.util.Map<DepartmentBranch, Student> branchStudents = new java.util.EnumMap<>(DepartmentBranch.class);

        int index = 1;
        for (DepartmentBranch branch : DepartmentBranch.values()) {
            User coord = saveUser(
                    branch.getCode() + " Coordinator",
                    "tpo." + branch.getCode().toLowerCase() + "@jecrc.ac.in",
                    UserRole.BRANCH_ADMIN,
                    Institution.JECRC_FOUNDATION,
                    branch
            );
            branchAdminTokens.put(branch, loginAdmin(coord.getEmail(), "AdminPass@123"));

            User studentUser = saveUser(
                    "Student " + branch.getCode(),
                    "student." + branch.getCode().toLowerCase() + "27@jecrc.ac.in",
                    UserRole.STUDENT,
                    Institution.JECRC_FOUNDATION,
                    branch
            );
            Student student = saveStudentProfile(
                    studentUser,
                    branch.getCode(),
                    "23EJC" + branch.getCode() + String.format("%03d", index++),
                    new BigDecimal("8.50")
            );
            branchStudents.put(branch, student);
        }

        // SUPER_ADMIN sees all 8 distinct branches and rejects deprecated AI filter
        mockMvc.perform(get("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(8));

        mockMvc.perform(get("/api/v1/students")
                        .param("branch", "AI")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isBadRequest());

        // Each of the 8 Branch Admins sees only their assigned branch and gets 403 for all other 7 branches
        for (DepartmentBranch ownBranch : DepartmentBranch.values()) {
            String token = branchAdminTokens.get(ownBranch);
            Student ownStudent = branchStudents.get(ownBranch);

            mockMvc.perform(get("/api/v1/students")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.totalElements").value(1))
                    .andExpect(jsonPath("$.data.content[0].branch").value(ownBranch.getCode()));

            mockMvc.perform(get("/api/v1/students/{id}", ownStudent.getId())
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.academicDetails.branch").value(ownBranch.getCode()));

            mockMvc.perform(get("/api/v1/students")
                            .param("branch", "AI")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isForbidden());

            for (DepartmentBranch otherBranch : DepartmentBranch.values()) {
                if (otherBranch == ownBranch) {
                    continue;
                }
                mockMvc.perform(get("/api/v1/students")
                                .param("branch", otherBranch.getCode())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                        .andExpect(status().isForbidden());

                mockMvc.perform(get("/api/v1/students/{id}", branchStudents.get(otherBranch).getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                        .andExpect(status().isForbidden());
            }
        }
    }

    private User saveUser(
            String fullName,
            String email,
            UserRole role,
            Institution institution,
            DepartmentBranch branch
    ) {
        User u = new User();
        u.setFullName(fullName);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode("AdminPass@123"));
        u.setRole(role);
        u.setInstitution(institution);
        u.setBranch(branch);
        u.setEnabled(true);
        u.setEmailVerified(true);
        return userRepository.save(u);
    }

    private Student saveStudentProfile(User user, String branch, String enrollment, BigDecimal cgpa) {
        Student s = new Student();
        s.setUser(user);
        s.setCollegeName("JECRC Foundation");
        s.setCourse("B.Tech");
        s.setBranch(branch);
        s.setEnrollmentNumber(enrollment);
        s.setCurrentSemester(7);
        s.setGraduationYear(2027);
        s.setCgpa(cgpa);
        s.setActiveBacklogs(0);
        s.setTotalBacklogs(0);
        s.setVerificationStatus(VerificationStatus.PENDING);
        s.setPlacementStatus(PlacementStatus.UNPLACED);
        s.setProfileCompletionPercentage(80);
        return studentRepository.save(s);
    }

    private String loginAdmin(String email, String password) throws Exception {
        LoginRequest req = new LoginRequest();
        req.setEmail(email);
        req.setPassword(password);
        req.setExpectedPortal(LoginPortal.ADMIN);
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();
    }

    @Test
    void unprofiledStudentUsers_enforcesRoleBranchFilteringPaginationSortingAndManualCreateCompatibility() throws Exception {
        User superAdmin = saveUser("Super Admin", "super.unprofiled@jecrc.ac.in", UserRole.SUPER_ADMIN, null, null);
        saveUser("IT Branch Admin", "admin.it.unprofiled@jecrc.ac.in", UserRole.BRANCH_ADMIN, Institution.JECRC_FOUNDATION, DepartmentBranch.IT);
        saveUser("Recruiter", "recruiter.unprofiled@acme.com", UserRole.COMPANY, null, null);

        User profiledIt = saveUser("Profiled IT", "profiled.it27@jecrc.ac.in", UserRole.STUDENT, Institution.JECRC_FOUNDATION, DepartmentBranch.IT);
        saveStudentProfile(profiledIt, "IT", "23BCON901", new BigDecimal("8.20"));

        User unprofiledIt1 = saveUser("Aarav IT", "aarav.it27@jecrc.ac.in", UserRole.STUDENT, Institution.JECRC_FOUNDATION, DepartmentBranch.IT);
        User unprofiledIt2 = saveUser("Bhavya IT", "bhavya.it27@jecrc.ac.in", UserRole.STUDENT, Institution.JECRC_FOUNDATION, DepartmentBranch.IT);
        User unprofiledCse = saveUser("Chirag CSE", "chirag.cse27@jecrc.ac.in", UserRole.STUDENT, Institution.JECRC_FOUNDATION, DepartmentBranch.CSE);
        User unprofiledAids = saveUser("Divya AIDS", "divya.aids27@jecrc.ac.in", UserRole.STUDENT, Institution.JECRC_FOUNDATION, DepartmentBranch.AIDS);

        String superToken = loginAdmin(superAdmin.getEmail(), "AdminPass@123");
        String itAdminToken = loginAdmin("admin.it.unprofiled@jecrc.ac.in", "AdminPass@123");

        // 1. SUPER_ADMIN lists all unprofiled STUDENT users across branches with pagination & sorting, excluding profiled/company/admin
        MvcResult superListRes = mockMvc.perform(get("/api/v1/students/unprofiled-users")
                        .param("page", "0")
                        .param("size", "2")
                        .param("sort", "fullName,asc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(4))
                .andExpect(jsonPath("$.data.content.length()").value(2))
                .andExpect(jsonPath("$.data.content[0].userId").value(unprofiledIt1.getId()))
                .andExpect(jsonPath("$.data.content[0].fullName").value("Aarav IT"))
                .andExpect(jsonPath("$.data.content[0].email").value("aarav.it27@jecrc.ac.in"))
                .andExpect(jsonPath("$.data.content[0].institution").value("JECRC_FOUNDATION"))
                .andExpect(jsonPath("$.data.content[0].branch").value("IT"))
                .andExpect(jsonPath("$.data.content[1].userId").value(unprofiledIt2.getId()))
                .andReturn();

        String rawBody = superListRes.getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(rawBody)
                .doesNotContain("password")
                .doesNotContain("refreshToken")
                .doesNotContain("accessToken");

        // 2. SUPER_ADMIN can filter by any official branch (e.g. AIDS, CSE)
        mockMvc.perform(get("/api/v1/students/unprofiled-users")
                        .param("branch", "AIDS")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].userId").value(unprofiledAids.getId()));

        mockMvc.perform(get("/api/v1/students/unprofiled-users")
                        .param("branch", "CSE")
                        .param("search", "chirag")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].userId").value(unprofiledCse.getId()));

        // 3. Disallowed sort property returns 400
        mockMvc.perform(get("/api/v1/students/unprofiled-users")
                        .param("sort", "password,asc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + superToken))
                .andExpect(status().isBadRequest());

        // 4. BRANCH_ADMIN sees only assigned IT branch and gets 403 on cross-branch query
        mockMvc.perform(get("/api/v1/students/unprofiled-users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));

        mockMvc.perform(get("/api/v1/students/unprofiled-users")
                        .param("branch", "CSE")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itAdminToken))
                .andExpect(status().isForbidden());

        // 5. Manual userId creation remains compatible, removes user from unprofiled list, and rejects duplicate creation (409)
        AdminCreateStudentRequest createReq = new AdminCreateStudentRequest();
        createReq.setUserId(unprofiledIt1.getId());
        createReq.setAcademicDetails(buildFullProfileRequest("23BCON990", new BigDecimal("8.90")).getAcademicDetails());

        mockMvc.perform(post("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.userId").value(unprofiledIt1.getId()))
                .andExpect(jsonPath("$.data.academicDetails.branch").value("IT"));

        mockMvc.perform(post("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/v1/students/unprofiled-users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + itAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].userId").value(unprofiledIt2.getId()));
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
