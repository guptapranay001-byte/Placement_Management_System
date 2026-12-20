package com.placement.resume.service;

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

        resumeService = new ResumeService(
                resumeRepository, studentRepository, validator, storageService, mapper
        );

        studentA = new Student();
        studentA.setId(10L);

        studentB = new Student();
        studentB.setId(20L);
    }

    @Test
    void uploadResume_savesPdfWithRandomizedFilenameAndVersion1() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "../../evil/my resume.pdf", MediaType.APPLICATION_PDF_VALUE, VALID_PDF_BYTES
        );

        when(studentRepository.findByUserId(100L)).thenReturn(Optional.of(studentA));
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
        when(studentRepository.findByUserId(100L)).thenReturn(Optional.of(studentA));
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
        when(studentRepository.findByUserId(100L)).thenReturn(Optional.of(studentA));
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

        when(studentRepository.findByUserId(100L)).thenReturn(Optional.of(studentA));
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

        when(studentRepository.findByUserId(100L)).thenReturn(Optional.of(studentA));
        when(resumeRepository.existsByStudentIdAndActiveTrue(10L)).thenReturn(true);
        when(resumeRepository.findMaxVersionNumberByStudentId(10L)).thenReturn(1);
        when(resumeRepository.saveAndFlush(any(Resume.class))).thenAnswer(inv -> {
            Resume r = inv.getArgument(0);
            r.setId(2L);
            return r;
        });

        ResumeResponse response = resumeService.replaceResume(100L, updatedFile);

        verify(resumeRepository).deactivateActiveByStudentId(10L);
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

        assertThatThrownBy(() -> resumeService.downloadVersionForStudent(100L, 99L))
                .isInstanceOf(ForbiddenOperationException.class);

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

        when(studentRepository.findByUserId(100L)).thenReturn(Optional.of(studentA));
        when(resumeRepository.findByStudentIdAndActiveTrue(10L)).thenReturn(Optional.of(active));

        resumeService.deleteCurrentResumeForStudent(100L);

        verify(resumeRepository).delete(active);
        assertThat(Files.exists(stored.absolutePath())).isFalse();

        ResumeStorageService.StoredResumeFile v1 = storageService.storePdf(10L, VALID_PDF_BYTES);
        active.setStorageKey(v1.storageKey());
        when(studentRepository.existsById(10L)).thenReturn(true);
        when(resumeRepository.findAllByStudentIdOrderByVersionNumberDesc(10L)).thenReturn(List.of(active));

        resumeService.deleteAllResumesByStudentId(10L);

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
}
