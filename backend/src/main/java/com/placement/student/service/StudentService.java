package com.placement.student.service;

import com.placement.application.repository.ApplicationRepository;
import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.service.InstitutionalEmailPolicy;
import com.placement.auth.service.RefreshTokenService;
import com.placement.auth.service.UserAccountLookupService;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.common.response.PagedResponse;
import com.placement.common.util.SearchLikeSupport;
import com.placement.common.util.SortValidationUtil;
import com.placement.common.util.TransactionFileCleanup;
import com.placement.resume.entity.Resume;
import com.placement.resume.repository.ResumeRepository;
import com.placement.resume.service.ResumeStorageService;
import com.placement.security.AdminScope;
import com.placement.security.BranchAccessService;
import com.placement.student.dto.*;
import com.placement.student.entity.AcademicRecord;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import com.placement.student.repository.StudentRepository;
import com.placement.student.repository.StudentSpecifications;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Business logic for student profile lifecycle, skills/certifications, completion tracking, and admin moderation.
 */
@Service
@RequiredArgsConstructor
public class StudentService {

    private static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of(
            "id",
            "enrollmentNumber",
            "collegeName",
            "course",
            "branch",
            "currentSemester",
            "graduationYear",
            "cgpa",
            "activeBacklogs",
            "verificationStatus",
            "placementStatus",
            "profileCompletionPercentage",
            "createdAt",
            "updatedAt",
            "user.fullName",
            "user.email"
    );

    private static final String ALLOWED_SORT_LIST =
            "id, enrollmentNumber, collegeName, course, branch, currentSemester, graduationYear, cgpa, activeBacklogs, verificationStatus, placementStatus, profileCompletionPercentage, createdAt, updatedAt, user.fullName, user.email";

    private static final Set<String> ALLOWED_UNPROFILED_USER_SORT_PROPERTIES = Set.of(
            "id",
            "fullName",
            "email",
            "institution",
            "branch",
            "createdAt"
    );

    private static final String ALLOWED_UNPROFILED_USER_SORT_LIST =
            "id, fullName, email, institution, branch, createdAt";

    private final StudentRepository studentRepository;
    private final UserAccountLookupService userAccountLookupService;
    private final ProfileCompletionCalculator completionCalculator;
    private final StudentMapper studentMapper;
    private final BranchAccessService branchAccessService;
    private final ApplicationRepository applicationRepository;
    private final ResumeRepository resumeRepository;
    private final ResumeStorageService resumeStorageService;
    private final RefreshTokenService refreshTokenService;

    @Transactional
    public StudentProfileResponse createOwnProfile(Long userId, StudentProfileRequest request) {
        User user = userAccountLookupService.getRequiredUserForUpdate(userId);
        if (user.getRole() != UserRole.STUDENT) {
            throw new ForbiddenOperationException("Only users with STUDENT role can create a student profile");
        }
        return createProfileForUser(user, request);
    }

    @Transactional
    public StudentProfileResponse createProfileByAdmin(Long actingUserId, AdminCreateStudentRequest request) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        User user = userAccountLookupService.getRequiredUserForUpdate(request.getUserId());
        if (user.getRole() != UserRole.STUDENT) {
            throw new BadRequestException("Student profile can only be linked to a user with STUDENT role");
        }
        DepartmentBranch targetBranch = resolveAuthoritativeBranch(user);
        branchAccessService.assertCanAccessStudentBranch(
                scope,
                targetBranch != null ? targetBranch.getCode() : null
        );
        return createProfileForUser(user, request);
    }

    @Transactional(readOnly = true)
    public StudentProfileResponse getOwnProfile(Long userId) {
        Student student = findDetailedStudentByUserId(userId);
        return studentMapper.toProfileResponse(student);
    }

    @Transactional
    public StudentProfileResponse updateOwnProfile(Long userId, StudentProfileRequest request) {
        Student student = findDetailedStudentByUserId(userId);
        String enrollmentNumber = normalizeEnrollment(request.getAcademicDetails().getEnrollmentNumber());
        if (studentRepository.existsByEnrollmentNumberIgnoreCaseAndIdNot(enrollmentNumber, student.getId())) {
            throw new DuplicateResourceException("Enrollment number is already registered to another student");
        }

        boolean academicFieldsChanged = hasProtectedAcademicChanges(student, request);
        studentMapper.applyProfileRequest(student, request);
        applyAuthoritativeInstitutionCollegeName(student, student.getUser());
        applyAuthoritativeUserBranch(student, student.getUser());

        if (student.getVerificationStatus() == VerificationStatus.VERIFIED && academicFieldsChanged) {
            student.setVerificationStatus(VerificationStatus.PENDING);
            student.setVerificationRemarks("Academic details updated by student; awaiting re-verification");
        }

        updateCompletionScore(student);
        Student saved = studentRepository.save(student);
        return studentMapper.toProfileResponse(saved);
    }

    @Transactional
    public StudentProfileResponse updateOwnSkills(Long userId, UpdateSkillsRequest request) {
        Student student = findDetailedStudentByUserId(userId);
        student.setSkills(studentMapper.normalizeSkills(request.getSkills()));
        updateCompletionScore(student);
        Student saved = studentRepository.save(student);
        return studentMapper.toProfileResponse(saved);
    }

    @Transactional
    public StudentProfileResponse updateOwnCertifications(Long userId, UpdateCertificationsRequest request) {
        Student student = findDetailedStudentByUserId(userId);
        student.setCertifications(studentMapper.mapCertifications(request.getCertifications()));
        updateCompletionScore(student);
        Student saved = studentRepository.save(student);
        return studentMapper.toProfileResponse(saved);
    }

    @Transactional(readOnly = true)
    public ProfileCompletionResponse getOwnProfileCompletion(Long userId) {
        Student student = findDetailedStudentByUserId(userId);
        return completionCalculator.calculate(student);
    }

    @Transactional(readOnly = true)
    public PagedResponse<StudentSummaryResponse> listStudents(
            Long actingUserId,
            String branch,
            Integer graduationYear,
            BigDecimal minCgpa,
            Integer maxBacklogs,
            VerificationStatus verificationStatus,
            PlacementStatus placementStatus,
            String search,
            Pageable pageable
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        String effectiveBranch = branchAccessService.resolveBranchFilter(scope, branch);
        validateSort(pageable, ALLOWED_SORT_PROPERTIES, ALLOWED_SORT_LIST);

        Specification<Student> spec = StudentSpecifications.filterBy(
                effectiveBranch, graduationYear, minCgpa, maxBacklogs, verificationStatus, placementStatus, search
        );
        Page<StudentSummaryResponse> page = studentRepository.findSummaryPage(spec, pageable);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public PagedResponse<UnprofiledStudentUserResponse> listUnprofiledStudentUsers(
            Long actingUserId,
            String branch,
            String search,
            Pageable pageable
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        String effectiveBranch = branchAccessService.resolveBranchFilter(scope, branch);
        validateSort(pageable, ALLOWED_UNPROFILED_USER_SORT_PROPERTIES, ALLOWED_UNPROFILED_USER_SORT_LIST);

        DepartmentBranch branchFilter = effectiveBranch == null
                ? null
                : DepartmentBranch.fromCode(effectiveBranch).orElse(null);
        String searchPattern = SearchLikeSupport.toContainsPattern(search);

        Page<UnprofiledStudentUserResponse> page = studentRepository
                .findUnprofiledStudentUsers(branchFilter, searchPattern, pageable)
                .map(UnprofiledStudentUserResponse::from);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public StudentProfileResponse getStudentById(Long actingUserId, Long studentId) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        Student student = findDetailedStudentById(studentId);
        assertCanAccessStudent(scope, student);
        return studentMapper.toProfileResponse(student);
    }

    @Transactional
    public StudentProfileResponse updateStudentByAdmin(
            Long actingUserId,
            Long studentId,
            StudentProfileRequest request
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        Student student = findDetailedStudentById(studentId);
        assertCanAccessStudent(scope, student);

        String enrollmentNumber = normalizeEnrollment(request.getAcademicDetails().getEnrollmentNumber());
        if (studentRepository.existsByEnrollmentNumberIgnoreCaseAndIdNot(enrollmentNumber, student.getId())) {
            throw new DuplicateResourceException("Enrollment number is already registered to another student");
        }

        studentMapper.applyProfileRequest(student, request);
        applyAuthoritativeInstitutionCollegeName(student, student.getUser());
        applyAuthoritativeUserBranch(student, student.getUser());
        branchAccessService.assertCanAccessStudentBranch(scope, student.getBranch());
        updateCompletionScore(student);
        Student saved = studentRepository.save(student);
        return studentMapper.toProfileResponse(saved);
    }

    @Transactional
    public StudentProfileResponse updateVerificationStatus(
            Long actingUserId,
            Long studentId,
            StudentVerificationRequest request
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        Student student = findDetailedStudentById(studentId);
        assertCanAccessStudent(scope, student);

        String remarks = request.getVerificationRemarks() == null ? null : request.getVerificationRemarks().trim();
        if (request.getVerificationStatus() == VerificationStatus.REJECTED && (remarks == null || remarks.isBlank())) {
            throw new BadRequestException("Verification remarks are required when rejecting a student profile");
        }

        student.setVerificationStatus(request.getVerificationStatus());
        student.setVerificationRemarks(remarks);
        Student saved = studentRepository.save(student);
        return studentMapper.toProfileResponse(saved);
    }

    @Transactional
    public StudentProfileResponse updatePlacementStatus(
            Long actingUserId,
            Long studentId,
            StudentPlacementStatusRequest request
    ) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        Student student = findDetailedStudentById(studentId);
        assertCanAccessStudent(scope, student);

        student.setPlacementStatus(request.getPlacementStatus());
        Student saved = studentRepository.save(student);
        return studentMapper.toProfileResponse(saved);
    }

    @Transactional
    public void deleteStudent(Long actingUserId, Long studentId) {
        branchAccessService.requireSuperAdmin(actingUserId);
        Long userId = studentRepository.findUserIdByStudentId(studentId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found with id: " + studentId));
        // Lock User before Student to respect the User -> Student lock ordering invariant.
        User user = userAccountLookupService.getRequiredUserForUpdate(userId);
        Student student = studentRepository.findByIdForUpdate(studentId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found with id: " + studentId));

        if (applicationRepository.existsByStudentId(studentId)) {
            throw new DuplicateResourceException("Cannot delete student because application history exists");
        }

        List<Resume> resumes = resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(studentId);
        List<String> storageKeys = resumes.stream()
                .map(Resume::getStorageKey)
                .filter(Objects::nonNull)
                .toList();
        if (!resumes.isEmpty()) {
            resumeRepository.deleteAll(resumes);
            resumeRepository.flush();
        }

        user.setEnabled(false);
        studentRepository.delete(student);
        studentRepository.flush();

        // Revoke tokens after flushing entity mutations because bulk update clears the persistence context.
        refreshTokenService.revokeAllUserTokens(userId);

        for (String storageKey : storageKeys) {
            TransactionFileCleanup.runAfterCommit(() -> resumeStorageService.deleteRequired(storageKey));
        }
    }

    private StudentProfileResponse createProfileForUser(User user, StudentProfileRequest request) {
        if (studentRepository.existsByUserId(user.getId())) {
            throw new DuplicateResourceException("Student profile already exists for this user");
        }

        String enrollmentNumber = normalizeEnrollment(request.getAcademicDetails().getEnrollmentNumber());
        if (studentRepository.existsByEnrollmentNumberIgnoreCase(enrollmentNumber)) {
            throw new DuplicateResourceException("Enrollment number is already registered");
        }

        Student student = new Student();
        student.setUser(user);
        student.setVerificationStatus(VerificationStatus.PENDING);
        student.setPlacementStatus(PlacementStatus.UNPLACED);
        studentMapper.applyProfileRequest(student, request);
        applyAuthoritativeInstitutionCollegeName(student, user);
        applyAuthoritativeUserBranch(student, user);
        updateCompletionScore(student);

        try {
            Student saved = studentRepository.saveAndFlush(student);
            return studentMapper.toProfileResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            if (studentRepository.existsByUserId(user.getId())) {
                throw new DuplicateResourceException("Student profile already exists for this user");
            }
            if (studentRepository.existsByEnrollmentNumberIgnoreCase(enrollmentNumber)) {
                throw new DuplicateResourceException("Enrollment number is already registered");
            }
            throw new DuplicateResourceException("Student profile conflicts with an existing record");
        }
    }

    private void updateCompletionScore(Student student) {
        ProfileCompletionResponse completion = completionCalculator.calculate(student);
        student.setProfileCompletionPercentage(completion.getCompletionPercentage());
    }

    private Student findDetailedStudentByUserId(Long userId) {
        return studentRepository.findDetailedByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found for user id: " + userId));
    }

    private Student findDetailedStudentById(Long studentId) {
        return studentRepository.findDetailedById(studentId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found with id: " + studentId));
    }

    private void applyAuthoritativeInstitutionCollegeName(Student student, User user) {
        if (user != null && user.getInstitution() != null) {
            student.setCollegeName(user.getInstitution().getDisplayName());
        }
    }

    private void applyAuthoritativeUserBranch(Student student, User user) {
        DepartmentBranch authoritativeBranch = resolveAuthoritativeBranch(user);
        if (authoritativeBranch != null) {
            student.setBranch(authoritativeBranch.getCode());
            return;
        }
        String rawBranch = student.getBranch();
        if (rawBranch == null || rawBranch.isBlank()) {
            throw new BadRequestException("Branch is required");
        }
        DepartmentBranch parsedBranch = DepartmentBranch.fromCode(rawBranch)
                .orElseThrow(() -> new BadRequestException(
                        "Unsupported branch code '" + rawBranch.trim()
                                + "'. Allowed JECRC Foundation branches: " + DepartmentBranch.allowedCodesDisplay()
                ));
        student.setBranch(parsedBranch.getCode());
    }

    private DepartmentBranch resolveAuthoritativeBranch(User user) {
        if (user == null) {
            return null;
        }
        if (user.getBranch() != null) {
            return user.getBranch();
        }
        if (user.getRole() == UserRole.STUDENT) {
            return InstitutionalEmailPolicy.evaluate(UserRole.STUDENT, user.getEmail(), false)
                    .branch()
                    .orElse(null);
        }
        return null;
    }

    private String resolveEffectiveCollegeName(User user, AcademicDetailsDto academic) {
        if (user != null && user.getInstitution() != null) {
            return user.getInstitution().getDisplayName();
        }
        return academic.getCollegeName().trim();
    }

    private String resolveEffectiveBranch(User user, AcademicDetailsDto academic) {
        DepartmentBranch authoritativeBranch = resolveAuthoritativeBranch(user);
        if (authoritativeBranch != null) {
            return authoritativeBranch.getCode();
        }
        if (academic.getBranch() == null || academic.getBranch().isBlank()) {
            return null;
        }
        return DepartmentBranch.fromCode(academic.getBranch())
                .map(DepartmentBranch::getCode)
                .orElseGet(() -> academic.getBranch().trim().toUpperCase(Locale.ROOT));
    }

    private boolean hasProtectedAcademicChanges(Student existing, StudentProfileRequest request) {
        AcademicDetailsDto academic = request.getAcademicDetails();
        String effectiveCollegeName = resolveEffectiveCollegeName(existing.getUser(), academic);
        String effectiveBranch = resolveEffectiveBranch(existing.getUser(), academic);
        int incomingTotalBacklogs = academic.getTotalBacklogs() != null
                ? academic.getTotalBacklogs()
                : academic.getActiveBacklogs();
        int existingTotalBacklogs = existing.getTotalBacklogs() != null ? existing.getTotalBacklogs() : 0;

        if (!Objects.equals(existing.getCollegeName(), effectiveCollegeName)
                || !Objects.equals(existing.getCourse(), academic.getCourse().trim())
                || !Objects.equals(existing.getBranch(), effectiveBranch)
                || !Objects.equals(existing.getEnrollmentNumber(), normalizeEnrollment(academic.getEnrollmentNumber()))
                || !Objects.equals(existing.getCurrentSemester(), academic.getCurrentSemester())
                || !Objects.equals(existing.getGraduationYear(), academic.getGraduationYear())
                || !decimalsEqual(existing.getCgpa(), academic.getCgpa())
                || !Objects.equals(existing.getActiveBacklogs(), academic.getActiveBacklogs())
                || existingTotalBacklogs != incomingTotalBacklogs) {
            return true;
        }

        EducationDetailsDto edu = request.getEducationDetails();
        AcademicRecord record = existing.getAcademicRecord();
        if (edu == null && record == null) {
            return false;
        }
        if (edu == null || record == null) {
            return true;
        }
        int existingGapYears = record.getGapYears() != null ? record.getGapYears() : 0;
        int incomingGapYears = edu.getGapYears() != null ? edu.getGapYears() : 0;
        return !Objects.equals(record.getTenthPassingYear(), edu.getTenthPassingYear())
                || !decimalsEqual(record.getTenthPercentage(), edu.getTenthPercentage())
                || !Objects.equals(record.getTwelfthPassingYear(), edu.getTwelfthPassingYear())
                || !decimalsEqual(record.getTwelfthPercentage(), edu.getTwelfthPercentage())
                || !Objects.equals(record.getDiplomaPassingYear(), edu.getDiplomaPassingYear())
                || !decimalsEqual(record.getDiplomaPercentage(), edu.getDiplomaPercentage())
                || !decimalsEqual(record.getTotalCredits(), edu.getTotalCredits())
                || existingGapYears != incomingGapYears;
    }

    private boolean decimalsEqual(BigDecimal first, BigDecimal second) {
        if (first == null && second == null) {
            return true;
        }
        if (first == null || second == null) {
            return false;
        }
        return first.compareTo(second) == 0;
    }

    private String normalizeEnrollment(String enrollmentNumber) {
        return enrollmentNumber == null ? "" : enrollmentNumber.trim().toUpperCase(Locale.ROOT);
    }

    private void assertCanAccessStudent(AdminScope scope, Student student) {
        if (scope.isSuperAdmin()) {
            return;
        }
        DepartmentBranch authoritativeUserBranch = resolveAuthoritativeBranch(student.getUser());
        String effectiveBranch = authoritativeUserBranch != null
                ? authoritativeUserBranch.getCode()
                : student.getBranch();
        branchAccessService.assertCanAccessStudentBranch(scope, effectiveBranch);
    }

    private void validateSort(Pageable pageable, Set<String> allowedProperties, String allowedList) {
        SortValidationUtil.validateSort(pageable, allowedProperties, allowedList);
    }
}
