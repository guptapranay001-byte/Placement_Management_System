package com.placement.offer.service;

import com.placement.common.exception.BadRequestException;
import com.placement.common.util.PdfFileSupport;
import com.placement.config.OfferProperties;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.nio.file.Path;

/**
 * Manages secure filesystem storage of offer-letter PDFs outside public static web resources.
 */
@Service
public class OfferLetterStorageService {

    private final Path rootLocation;

    public OfferLetterStorageService(OfferProperties offerProperties) {
        this.rootLocation = PdfFileSupport.initializeRoot(offerProperties.getLetterStorageDir(), "offer-letter");
    }

    public PdfFileSupport.StoredPdf storePdf(Long offerId, byte[] content) {
        if (offerId == null || offerId <= 0) {
            throw new BadRequestException("Invalid offer ID for offer letter storage");
        }
        return PdfFileSupport.storePdf(rootLocation, "offer-" + offerId, content, "offer-letter");
    }

    public Resource loadAsResource(String storageKey) {
        return PdfFileSupport.loadAsResource(
                rootLocation, storageKey, "Offer letter file is missing from storage", "offer-letter"
        );
    }

    public void deleteRequired(String storageKey) {
        PdfFileSupport.deleteRequired(
                rootLocation, storageKey, "Failed to delete offer letter file from storage", "offer-letter"
        );
    }

    public void deleteQuietly(String storageKey) {
        PdfFileSupport.deleteQuietly(rootLocation, storageKey, "offer-letter");
    }

    Path resolveSafePath(String storageKey) {
        return PdfFileSupport.resolveSafePath(rootLocation, storageKey, "offer-letter");
    }

    public Path getRootLocation() {
        return rootLocation;
    }
}
