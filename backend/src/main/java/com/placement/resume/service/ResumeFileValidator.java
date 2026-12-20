package com.placement.resume.service;

import com.placement.common.util.PdfFileSupport;
import com.placement.config.ResumeProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Validates uploaded resume PDFs by delegating to {@link PdfFileSupport}.
 */
@Component
@RequiredArgsConstructor
public class ResumeFileValidator {

    private final ResumeProperties resumeProperties;

    public ValidatedPdf validate(MultipartFile file) {
        PdfFileSupport.ValidatedPdf validated = PdfFileSupport.validatePdf(
                file,
                resumeProperties.getMaxFileSizeBytes(),
                "Resume",
                "resume.pdf"
        );
        return new ValidatedPdf(
                validated.originalFilename(),
                validated.contentType(),
                validated.fileSize(),
                validated.content()
        );
    }

    String sanitizeFilename(String rawFilename) {
        return PdfFileSupport.sanitizeFilename(rawFilename, "resume.pdf");
    }

    public record ValidatedPdf(
            String originalFilename,
            String contentType,
            long fileSize,
            byte[] content
    ) {
    }
}
