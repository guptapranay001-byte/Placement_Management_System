package com.placement.resume.service;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.service.InstitutionalEmailPolicy;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.common.util.TransactionFileCleanup;
import com.placement.resume.dto.ResumeDownloadPayload;
import com.placement.resume.dto.ResumeResponse;
import com.placement.resume.dto.ResumeVersionHistoryResponse;
import com.placement.resume.entity.Resume;
import com.placement.resume.repository.ResumeRepository;
import com.placement.security.AdminScope;
import com.placement.security.BranchAccessService;
import com.placement.student.entity.Student;
import com.placement.student.repository.StudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Business logic for student and admin resume uploads, replacement, version history, downloads, and deletions.
 */
@Service
@RequiredArgsConstructor
public class ResumeService {

    private final ResumeRepository resumeRepository;
    private final StudentRepository studentRepository;
    private final ResumeFileValidator fileValidator;
    private final ResumeStorageService storageService;
    private final ResumeMapper resumeMapper;
    private final BranchAccessService branchAccessService;

    @Transactional
    public ResumeResponse uploadResume(Long userId, MultipartFile file) {
        Student student = requireLockedStudentByUserId(userId);
        if (resumeRepository.existsByStudentIdAndActiveTrue(student.getId())) {
            throw new DuplicateResourceException(
                    "An active resume already exists. Use PUT /api/v1/resumes/me to upload a new version."
            );
        }
        return persistNewVersion(student, file, false);
    }

    @Transactional
    public ResumeResponse replaceResume(Long userId, MultipartFile file) {
        Student student = requireLockedStudentByUserId(userId);
        if (!resumeRepository.existsByStudentIdAndActiveTrue(student.getId())) {
            throw new ResourceNotFoundException(
                    "No active resume found to replace. Use POST /api/v1/resumes/me to upload a resume first."
            );
        }
        return persistNewVersion(student, file, true);
    }

    @Transactional(readOnly = true)
    public ResumeResponse getCurrentResumeForStudent(Long userId) {
        Student student = requireStudentByUserId(userId);
        Resume active = requireActiveResume(student.getId());
        return resumeMapper.toResponse(active);
    }

    @Transactional(readOnly = true)
    public ResumeDownloadPayload downloadCurrentResumeForStudent(Long userId) {
        Student student = requireStudentByUserId(userId);
        Resume active = requireActiveResume(student.getId());
        return buildDownloadPayload(active);
    }

    @Transactional(readOnly = true)
    public ResumeVersionHistoryResponse getVersionHistoryForStudent(Long userId) {
        Student student = requireStudentByUserId(userId);
        List<Resume> resumes = resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(student.getId());
        return resumeMapper.toHistoryResponse(student.getId(), resumes);
    }

    @Transactional(readOnly = true)
    public ResumeDownloadPayload downloadVersionForStudent(Long userId, Long versionId) {
        Student student = requireStudentByUserId(userId);
        Resume resume = resumeRepository.findDetailedById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException("Resume version not found with id: " + versionId));

        if (!resume.getStudent().getId().equals(student.getId())) {
            throw new ForbiddenOperationException("You are not authorized to access another student's resume");
        }
        return buildDownloadPayload(resume);
    }

    @Transactional
    public void deleteCurrentResumeForStudent(Long userId) {
        Student student = requireLockedStudentByUserId(userId);
        Resume active = requireActiveResume(student.getId());
        String storageKey = active.getStorageKey();

        resumeRepository.delete(active);
        resumeRepository.flush();
        TransactionFileCleanup.runAfterCommit(() -> storageService.deleteRequired(storageKey));
    }

    @Transactional(readOnly = true)
    public ResumeResponse getCurrentResumeByStudentId(Long actingUserId, Long studentId) {
        requireAuthorizedStudent(actingUserId, studentId);
        Resume active = requireActiveResume(studentId);
        return resumeMapper.toResponse(active);
    }

    @Transactional(readOnly = true)
    public ResumeVersionHistoryResponse getVersionHistoryByStudentId(Long actingUserId, Long studentId) {
        requireAuthorizedStudent(actingUserId, studentId);
        List<Resume> resumes = resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(studentId);
        return resumeMapper.toHistoryResponse(studentId, resumes);
    }

    @Transactional(readOnly = true)
    public ResumeDownloadPayload downloadCurrentResumeByStudentId(Long actingUserId, Long studentId) {
        requireAuthorizedStudent(actingUserId, studentId);
        Resume active = requireActiveResume(studentId);
        return buildDownloadPayload(active);
    }

    @Transactional(readOnly = true)
    public ResumeDownloadPayload downloadVersionByStudentId(Long actingUserId, Long studentId, Long versionId) {
        requireAuthorizedStudent(actingUserId, studentId);
        Resume resume = resumeRepository.findDetailedById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException("Resume version not found with id: " + versionId));

        if (!resume.getStudent().getId().equals(studentId)) {
            throw new ResourceNotFoundException(
                    "Resume version " + versionId + " does not belong to student id: " + studentId
            );
        }
        return buildDownloadPayload(resume);
    }

    @Transactional
    public void deleteAllResumesByStudentId(Long actingUserId, Long studentId) {
        branchAccessService.requireSuperAdmin(actingUserId);
        Student student = requireLockedStudentById(studentId);
        List<Resume> resumes = resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(student.getId());
        if (resumes.isEmpty()) {
            throw new ResourceNotFoundException("No resumes found for student id: " + studentId);
        }

        List<String> keysToDelete = resumes.stream()
                .map(Resume::getStorageKey)
                .toList();

        resumeRepository.deleteAllInBatch(resumes);
        resumeRepository.flush();

        for (String key : keysToDelete) {
            TransactionFileCleanup.runAfterCommit(() -> storageService.deleteRequired(key));
        }
    }

    private ResumeResponse persistNewVersion(
            Student student,
            MultipartFile file,
            boolean deactivatePrevious
    ) {
        ResumeFileValidator.ValidatedPdf validated = fileValidator.validate(file);
        Long studentId = student.getId();
        int nextVersion = resumeRepository.findMaxVersionNumberByStudentId(studentId) + 1;
        ResumeStorageService.StoredResumeFile stored = storageService.storePdf(studentId, validated.content());

        boolean syncActive = TransactionSynchronizationManager.isSynchronizationActive();
        if (syncActive) {
            TransactionFileCleanup.runOnRollback(() -> storageService.deleteQuietly(stored.storageKey()));
        }

        try {
            Student managedStudent = student;
            if (deactivatePrevious) {
                resumeRepository.deactivateActiveByStudentId(studentId);
                // Re-fetch managed Student after bulk @Modifying(clearAutomatically = true)
                managedStudent = requireLockedStudentById(studentId);
            }

            Resume resume = new Resume();
            resume.setStudent(managedStudent);
            resume.setOriginalFilename(validated.originalFilename());
            resume.setStorageFilename(stored.storageFilename());
            resume.setStorageKey(stored.storageKey());
            resume.setFileSize(validated.fileSize());
            resume.setContentType(validated.contentType());
            resume.setVersionNumber(nextVersion);
            resume.setActive(true);

            Resume saved = resumeRepository.saveAndFlush(resume);
            return resumeMapper.toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            if (!syncActive) {
                storageService.deleteQuietly(stored.storageKey());
            }
            throw new DuplicateResourceException("A concurrent resume operation conflicted. Please retry.");
        } catch (RuntimeException ex) {
            if (!syncActive) {
                storageService.deleteQuietly(stored.storageKey());
            }
            throw ex;
        }
    }

    private ResumeDownloadPayload buildDownloadPayload(Resume resume) {
        Resource resource = storageService.loadAsResource(resume.getStorageKey());
        return new ResumeDownloadPayload(
                resource,
                resume.getOriginalFilename(),
                resume.getContentType(),
                resume.getFileSize()
        );
    }

    private Student requireStudentByUserId(Long userId) {
        return studentRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Student profile not found for user id: " + userId
                ));
    }

    private Student requireLockedStudentByUserId(Long userId) {
        return studentRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Student profile not found for user id: " + userId
                ));
    }

    private Student requireLockedStudentById(Long studentId) {
        return studentRepository.findByIdForUpdate(studentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Student profile not found with id: " + studentId
                ));
    }

    private Student requireAuthorizedStudent(Long actingUserId, Long studentId) {
        AdminScope scope = branchAccessService.requireAdminScope(actingUserId);
        Student student = studentRepository.findDetailedById(studentId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found with id: " + studentId));
        if (!scope.isSuperAdmin()) {
            branchAccessService.assertCanAccessStudentBranch(scope, resolveAuthoritativeBranch(student));
        }
        return student;
    }

    private String resolveAuthoritativeBranch(Student student) {
        User user = student.getUser();
        if (user != null) {
            if (user.getBranch() != null) {
                return user.getBranch().getCode();
            }
            if (user.getRole() == UserRole.STUDENT) {
                String derived = InstitutionalEmailPolicy.evaluate(UserRole.STUDENT, user.getEmail(), false)
                        .branch()
                        .map(DepartmentBranch::getCode)
                        .orElse(null);
                if (derived != null) {
                    return derived;
                }
            }
        }
        return student.getBranch();
    }

    private Resume requireActiveResume(Long studentId) {
        return resumeRepository.findByStudentIdAndActiveTrue(studentId)
                .orElseThrow(() -> new ResourceNotFoundException("No active resume found for student"));
    }
}
