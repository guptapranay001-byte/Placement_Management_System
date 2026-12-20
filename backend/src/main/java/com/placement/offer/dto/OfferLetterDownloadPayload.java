package com.placement.offer.dto;

import org.springframework.core.io.Resource;

/**
 * Internal bundle holding resolved PDF resource and safe filename metadata for offer-letter download.
 */
public record OfferLetterDownloadPayload(
        Resource resource,
        String originalFilename,
        String contentType,
        long fileSize
) {
}
