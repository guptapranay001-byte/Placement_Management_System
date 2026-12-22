package com.placement.resume.service;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.exception.BadRequestException;
import com.placement.common.exception.DuplicateResourceException;
import com.placement.common.exception.ForbiddenOperationException;
import com.placement.common.exception.PayloadTooLargeException;
import com.placement.common.exception.ResourceNotFoundException;
import com.placement.config.ResumeProperties;
import com.placement.resume.dto.ResumeDownloadPayload;
import com.placement.resume.dto.ResumeResponse;
import com.placement.resume.dto.ResumeVersionHistoryResponse;
import com.placement.resume.entity.Resume;
import com.placement.resume.repository.ResumeRepository;
import com.placement.security.AdminScope;
import com.placement.security.AdminScopeResolver;
import com.placement.security.BranchAccessService;
import com.placement.student.entity.Student;
import com.placement.student.repository.StudentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ResumeServiceTest {

    private static final byte[] VALID_PDF_BYTES = (
            "%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>\nendobj\n%%EOF\n"
    ).getBytes(StandardCharsets.UTF_8);

    @TempDir
    Path tempDir;

    @Mock
    private ResumeRepository resumeRepository;

    @Mock
    private StudentRepository studentRepository;

    @Mock
    private AdminScopeResolver adminScopeResolver;

    private ResumeStorageService storageService;
    private ResumeService resumeService;
    private Student studentA;
    private Student studentB;

    @BeforeEach
    void setUp() {
        ResumeProperties properties = new ResumeProperties();
        properties.setStorageDir(tempDir.toString());
        properties.setMaxFileSizeBytes(1024L);

        ResumeFileValidator validator = new ResumeFileValidator(properties);
        storageService = new ResumeStorageService(properties);
        ResumeMapper mapper = new ResumeMapper();
        BranchAccessService branchAccessService = new BranchAccessService(adminScopeResolver);

        resumeService = new ResumeService(
                resumeRepository, studentRepository, validator, storageService, mapper, branchAccessService
        );

        User userA = new User();
        userA.setId(100L);
        userA.setEmail("student.it27@jecrc.ac.in");
        userA.setRole(UserRole.STUDENT);
        userA.setBranch(DepartmentBranch.IT);

        studentA = new Student();
        studentA.setId(10L);
        studentA.setUser(userA);
        studentA.setBranch("IT");

        User userB = new User();
        userB.setId(200L);
        userB.setEmail("student.cse27@jecrc.ac.in");
        userB.setRole(UserRole.STUDENT);
        userB.setBranch(DepartmentBranch.CSE);

        studentB = new Student();
        studentB.setId(20L);
        studentB.setUser(userB);
        studentB.setBranch("CSE");
    }

    @Test
    void uploadResume_savesPdfWithRandomizedFilenameAndVersion1() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "../../evil/my resume.pdf", MediaType.APPLICATION_PDF_VALUE, VALID_PDF_BYTES
        );

        when(studentRepository.findByUserIdForUpdate(100L)).thenReturn(Optional.of(studentA));
        when(resumeRepository.existsByStudentIdAndActiveTrue(10L)).thenReturn(false);
        when(resumeRepository.findMaxVersionNumberByStudentId(10L)).thenReturn(0);
        when(resumeRepository.saveAndFlush(any(Resume.class))).thenAnswer(inv -> {
            Resume r = inv.getArgument(0);
            r.setId(1L);
            return r;
        });

        ResumeResponse response = resumeService.uploadResume(100L, file);

        ArgumentCaptor<Resume> captor = ArgumentCaptor.forClass(Resume.class);
        verify(resumeRepository).saveAndFlush(captor.capture());

        Resume saved = captor.getValue();
        assertThat(saved.getOriginalFilename()).isEqualTo("my resume.pdf");
        assertThat(saved.getStorageFilename()).endsWith(".pdf").isNotEqualTo("my resume.pdf");
        assertThat(saved.getStorageKey()).startsWith("student-10/");
        assertThat(Files.exists(storageService.resolveSafePath(saved.getStorageKey()))).isTrue();
        assertThat(response.getVersionNumber()).isEqualTo(1);
        assertThat(response.isActive()).isTrue();
    }

    @Test
    void uploadResume_rejectsNonPdfExtensionMimeAndSpoofedContent() {
        when(studentRepository.findByUserIdForUpdate(100L)).thenReturn(Optional.of(studentA));
        when(resumeRepository.existsByStudentIdAndActiveTrue(10L)).thenReturn(false);

        MockMultipartFile wrongExtension = new MockMultipartFile(
                "file", "resume.txt", MediaType.APPLICATION_PDF_VALUE, VALID_PDF_BYTES
        );
        assertThatThrownBy(() -> resumeService.uploadResume(100L, wrongExtension))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining(".pdf");

        MockMultipartFile wrongMime = new MockMultipartFile(
                "file", "resume.pdf", MediaType.TEXT_PLAIN_VALUE, VALID_PDF_BYTES
        );
        assertThatThrownBy(() -> resumeService.uploadResume(100L, wrongMime))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("content type");

        MockMultipartFile spoofedPdf = new MockMultipartFile(
                "file", "resume.pdf", MediaType.APPLICATION_PDF_VALUE,
                "plain text pretending to be pdf".getBytes(StandardCharsets.UTF_8)
        );
        assertThatThrownBy(() -> resumeService.uploadResume(100L, spoofedPdf))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("valid PDF");
    }

    @Test
    void uploadResume_rejectsOversizedFileAndDuplicateActiveResume() {
        when(studentRepository.findByUserIdForUpdate(100L)).thenReturn(Optional.of(studentA));
        when(resumeRepository.existsByStudentIdAndActiveTrue(10L)).thenReturn(false);

        byte[] oversized = new byte[2048];
        System.arraycopy(VALID_PDF_BYTES, 0, oversized, 0, VALID_PDF_BYTES.length);
        MockMultipartFile tooBig = new MockMultipartFile(
                "file", "resume.pdf", MediaType.APPLICATION_PDF_VALUE, oversized
        );

        assertThatThrownBy(() -> resumeService.uploadResume(100L, tooBig))
                .isInstanceOf(PayloadTooLargeException.class);

        when(resumeRepository.existsByStudentIdAndActiveTrue(10L)).thenReturn(true);
        MockMultipartFile validFile = new MockMultipartFile(
                "file", "resume.pdf", MediaType.APPLICATION_PDF_VALUE, VALID_PDF_BYTES
        );

        assertThatThrownBy(() -> resumeService.uploadResume(100L, validFile))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void uploadResume_cleansUpStoredFileWhenDatabaseSaveFails() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "resume.pdf", MediaType.APPLICATION_PDF_VALUE, VALID_PDF_BYTES
        );

        when(studentRepository.findByUserIdForUpdate(100L)).thenReturn(Optional.of(studentA));
        when(resumeRepository.existsByStudentIdAndActiveTrue(10L)).thenReturn(false);
        when(resumeRepository.findMaxVersionNumberByStudentId(10L)).thenReturn(0);
        when(resumeRepository.saveAndFlush(any(Resume.class))).thenThrow(new RuntimeException("DB error"));

        assertThatThrownBy(() -> resumeService.uploadResume(100L, file))
                .isInstanceOf(RuntimeException.class);

        try (var files = Files.walk(tempDir)) {
            long regularFiles = files.filter(Files::isRegularFile).count();
            assertThat(regularFiles).isZero();
        }
    }

    @Test
    void replaceResume_deactivatesPreviousAndIncrementsVersionNumber() {
        MockMultipartFile updatedFile = new MockMultipartFile(
                "file", "updated.pdf", MediaType.APPLICATION_PDF_VALUE, VALID_PDF_BYTES
        );

        when(studentRepository.findByUserIdForUpdate(100L)).thenReturn(Optional.of(studentA));
        when(resumeRepository.existsByStudentIdAndActiveTrue(10L)).thenReturn(true);
        when(resumeRepository.findMaxVersionNumberByStudentId(10L)).thenReturn(1);
        when(studentRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(studentA));
        when(resumeRepository.saveAndFlush(any(Resume.class))).thenAnswer(inv -> {
            Resume r = inv.getArgument(0);
            r.setId(2L);
            return r;
        });

        ResumeResponse response = resumeService.replaceResume(100L, updatedFile);

        verify(studentRepository).findByUserIdForUpdate(100L);
        verify(resumeRepository).deactivateActiveByStudentId(10L);
        verify(studentRepository).findByIdForUpdate(10L);
        assertThat(response.getVersionNumber()).isEqualTo(2);
        assertThat(response.isActive()).isTrue();
    }

    @Test
    void downloadVersionForStudent_blocksAccessingAnotherStudentsResumeAndHandlesMissingFile() {
        Resume otherStudentResume = new Resume();
        otherStudentResume.setId(99L);
        otherStudentResume.setStudent(studentB);
        otherStudentResume.setStorageKey("student-20/nonexistent.pdf");
        otherStudentResume.setOriginalFilename("other.pdf");
        otherStudentResume.setContentType(MediaType.APPLICATION_PDF_VALUE);
        otherStudentResume.setFileSize((long) VALID_PDF_BYTES.length);

        when(studentRepository.findByUserId(100L)).thenReturn(Optional.of(studentA));
        when(resumeRepository.findDetailedById(99L)).thenReturn(Optional.of(otherStudentResume));
        when(resumeRepository.findDetailedById(999L)).thenReturn(Optional.empty());

        // Foreign and nonexistent version IDs must produce the exact same ResourceNotFoundException (404)
        assertThatThrownBy(() -> resumeService.downloadVersionForStudent(100L, 99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Resume version not found with id: 99");
        assertThatThrownBy(() -> resumeService.downloadVersionForStudent(100L, 999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Resume version not found with id: 999");

        Resume ownMissingFile = new Resume();
        ownMissingFile.setId(50L);
        ownMissingFile.setStudent(studentA);
        ownMissingFile.setStorageKey("student-10/missing.pdf");
        ownMissingFile.setOriginalFilename("missing.pdf");
        ownMissingFile.setContentType(MediaType.APPLICATION_PDF_VALUE);
        ownMissingFile.setFileSize(100L);

        when(resumeRepository.findDetailedById(50L)).thenReturn(Optional.of(ownMissingFile));

        assertThatThrownBy(() -> resumeService.downloadVersionForStudent(100L, 50L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("missing from storage");
    }

    @Test
    void storageService_blocksPathTraversalAttempts() {
        assertThatThrownBy(() -> storageService.resolveSafePath("../../etc/passwd"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> storageService.resolveSafePath("/etc/passwd"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void deleteCurrentAndAdminDeleteAll_removeDatabaseRecordsAndFiles() throws Exception {
        ResumeStorageService.StoredResumeFile stored = storageService.storePdf(10L, VALID_PDF_BYTES);

        Resume active = new Resume();
        active.setId(1L);
        active.setStudent(studentA);
        active.setStorageKey(stored.storageKey());
        active.setOriginalFilename("cv.pdf");
        active.setContentType(MediaType.APPLICATION_PDF_VALUE);
        active.setFileSize((long) VALID_PDF_BYTES.length);
        active.setVersionNumber(1);
        active.setActive(true);

        when(studentRepository.findByUserIdForUpdate(100L)).thenReturn(Optional.of(studentA));
        when(resumeRepository.findByStudentIdAndActiveTrue(10L)).thenReturn(Optional.of(active));

        resumeService.deleteCurrentResumeForStudent(100L);

        verify(studentRepository).findByUserIdForUpdate(100L);
        verify(resumeRepository).delete(active);
        assertThat(Files.exists(stored.absolutePath())).isFalse();

        ResumeStorageService.StoredResumeFile v1 = storageService.storePdf(10L, VALID_PDF_BYTES);
        active.setStorageKey(v1.storageKey());
        when(adminScopeResolver.resolveForUser(1L)).thenReturn(new AdminScope(1L, UserRole.SUPER_ADMIN, null));
        when(studentRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(studentA));
        when(resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(10L)).thenReturn(List.of(active));

        resumeService.deleteAllResumesByStudentId(1L, 10L);

        verify(studentRepository).findByIdForUpdate(10L);
        verify(resumeRepository).deleteAllInBatch(List.of(active));
        assertThat(Files.exists(v1.absolutePath())).isFalse();
    }

    @Test
    void downloadCurrentAndHistory_returnExpectedMetadata() {
        ResumeStorageService.StoredResumeFile stored = storageService.storePdf(10L, VALID_PDF_BYTES);

        Resume active = new Resume();
        active.setId(5L);
        active.setStudent(studentA);
        active.setStorageKey(stored.storageKey());
        active.setOriginalFilename("ishan_cv.pdf");
        active.setContentType(MediaType.APPLICATION_PDF_VALUE);
        active.setFileSize((long) VALID_PDF_BYTES.length);
        active.setVersionNumber(2);
        active.setActive(true);

        when(studentRepository.findByUserId(100L)).thenReturn(Optional.of(studentA));
        when(resumeRepository.findByStudentIdAndActiveTrue(10L)).thenReturn(Optional.of(active));
        when(resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(10L)).thenReturn(List.of(active));

        ResumeDownloadPayload payload = resumeService.downloadCurrentResumeForStudent(100L);
        assertThat(payload.originalFilename()).isEqualTo("ishan_cv.pdf");
        assertThat(payload.resource().exists()).isTrue();

        ResumeVersionHistoryResponse history = resumeService.getVersionHistoryForStudent(100L);
        assertThat(history.getActiveVersionNumber()).isEqualTo(2);
        assertThat(history.getTotalVersions()).isEqualTo(1);
    }

    @Test
    void adminResumeAccess_enforcesBranchIsolationAndSuperAdminOnlyDelete() {
        AdminScope superScope = new AdminScope(1L, UserRole.SUPER_ADMIN, null);
        AdminScope itScope = new AdminScope(2L, UserRole.BRANCH_ADMIN, DepartmentBranch.IT);
        when(adminScopeResolver.resolveForUser(1L)).thenReturn(superScope);
        when(adminScopeResolver.resolveForUser(2L)).thenReturn(itScope);

        ResumeStorageService.StoredResumeFile storedA = storageService.storePdf(10L, VALID_PDF_BYTES);
        Resume resumeA = new Resume();
        resumeA.setId(101L);
        resumeA.setStudent(studentA);
        resumeA.setStorageKey(storedA.storageKey());
        resumeA.setOriginalFilename("it_cv.pdf");
        resumeA.setContentType(MediaType.APPLICATION_PDF_VALUE);
        resumeA.setFileSize((long) VALID_PDF_BYTES.length);
        resumeA.setVersionNumber(1);
        resumeA.setActive(true);

        Resume resumeB = new Resume();
        resumeB.setId(202L);
        resumeB.setStudent(studentB);
        resumeB.setStorageKey("student-20/cse.pdf");
        resumeB.setOriginalFilename("cse_cv.pdf");
        resumeB.setContentType(MediaType.APPLICATION_PDF_VALUE);
        resumeB.setFileSize((long) VALID_PDF_BYTES.length);
        resumeB.setVersionNumber(1);
        resumeB.setActive(true);

        when(studentRepository.findDetailedById(10L)).thenReturn(Optional.of(studentA));
        when(studentRepository.findDetailedById(20L)).thenReturn(Optional.of(studentB));
        when(resumeRepository.findByStudentIdAndActiveTrue(10L)).thenReturn(Optional.of(resumeA));
        when(resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(10L)).thenReturn(List.of(resumeA));
        when(resumeRepository.findDetailedById(101L)).thenReturn(Optional.of(resumeA));
        when(resumeRepository.findDetailedById(202L)).thenReturn(Optional.of(resumeB));

        // Same-branch BRANCH_ADMIN succeeds for metadata, versions, and downloads
        assertThat(resumeService.getCurrentResumeByStudentId(2L, 10L).getOriginalFilename()).isEqualTo("it_cv.pdf");
        assertThat(resumeService.getVersionHistoryByStudentId(2L, 10L).getTotalVersions()).isEqualTo(1);
        assertThat(resumeService.downloadCurrentResumeByStudentId(2L, 10L).originalFilename()).isEqualTo("it_cv.pdf");
        assertThat(resumeService.downloadVersionByStudentId(2L, 10L, 101L).originalFilename()).isEqualTo("it_cv.pdf");

        // Version belonging to another student is rejected even for authorized studentId
        assertThatThrownBy(() -> resumeService.downloadVersionByStudentId(2L, 10L, 202L))
                .isInstanceOf(ResourceNotFoundException.class);

        // Cross-branch BRANCH_ADMIN rejected on all read/download operations
        assertThatThrownBy(() -> resumeService.getCurrentResumeByStudentId(2L, 20L))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> resumeService.getVersionHistoryByStudentId(2L, 20L))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> resumeService.downloadCurrentResumeByStudentId(2L, 20L))
                .isInstanceOf(ForbiddenOperationException.class);
        assertThatThrownBy(() -> resumeService.downloadVersionByStudentId(2L, 20L, 202L))
                .isInstanceOf(ForbiddenOperationException.class);

        // BRANCH_ADMIN cannot delete resumes; SUPER_ADMIN can read across branches
        assertThatThrownBy(() -> resumeService.deleteAllResumesByStudentId(2L, 10L))
                .isInstanceOf(ForbiddenOperationException.class);

        when(resumeRepository.findByStudentIdAndActiveTrue(20L)).thenReturn(Optional.of(resumeB));
        assertThat(resumeService.getCurrentResumeByStudentId(1L, 20L).getOriginalFilename()).isEqualTo("cse_cv.pdf");
    }
}
