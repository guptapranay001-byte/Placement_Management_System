package com.placement.resume.service;

import com.placement.common.exception.BadRequestException;
import com.placement.common.util.PdfFileSupport;
import com.placement.config.ResumeProperties;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.nio.file.Path;

/**
 * Manages secure filesystem storage of PDF resumes outside public static web paths.
 */
@Service
public class ResumeStorageService {

    private final Path rootLocation;

    public ResumeStorageService(ResumeProperties resumeProperties) {
        this.rootLocation = PdfFileSupport.initializeRoot(resumeProperties.getStorageDir(), "resume");
    }

    public StoredResumeFile storePdf(Long studentId, byte[] content) {
        if (studentId == null || studentId <= 0) {
            throw new BadRequestException("Invalid student ID for resume storage");
        }
        PdfFileSupport.StoredPdf stored = PdfFileSupport.storePdf(
                rootLocation, "student-" + studentId, content, "resume"
        );
        return new StoredResumeFile(stored.storageFilename(), stored.storageKey(), stored.absolutePath());
    }

    public Resource loadAsResource(String storageKey) {
        return PdfFileSupport.loadAsResource(
                rootLocation, storageKey, "Resume file is missing from storage", "resume"
        );
    }

    public void deleteRequired(String storageKey) {
        PdfFileSupport.deleteRequired(
                rootLocation, storageKey, "Failed to delete resume file from storage", "resume"
        );
    }

    public void deleteQuietly(String storageKey) {
        PdfFileSupport.deleteQuietly(rootLocation, storageKey, "resume");
    }

    Path resolveSafePath(String storageKey) {
        return PdfFileSupport.resolveSafePath(rootLocation, storageKey, "resume");
    }

    public Path getRootLocation() {
        return rootLocation;
    }

    public record StoredResumeFile(String storageFilename, String storageKey, Path absolutePath) {
    }
}
