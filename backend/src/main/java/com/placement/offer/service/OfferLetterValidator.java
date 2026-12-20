package com.placement.offer.service;

import com.placement.common.util.PdfFileSupport;
import com.placement.config.OfferProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Validates uploaded offer-letter PDFs using {@link PdfFileSupport} and configured max file size.
 */
@Component
@RequiredArgsConstructor
public class OfferLetterValidator {

    private final OfferProperties offerProperties;

    public PdfFileSupport.ValidatedPdf validate(MultipartFile file) {
        return PdfFileSupport.validatePdf(
                file,
                offerProperties.getMaxLetterFileSizeBytes(),
                "Offer letter",
                "offer-letter.pdf"
        );
    }
}
