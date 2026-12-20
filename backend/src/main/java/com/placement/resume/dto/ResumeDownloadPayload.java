package com.placement.resume.dto;

import org.springframework.core.io.Resource;

/**
 * Internal download bundle carrying the resolved PDF resource and safe download metadata.
 */
public record ResumeDownloadPayload(
        Resource resource,
        String originalFilename,
        String contentType,
        long fileSize
) {
}
