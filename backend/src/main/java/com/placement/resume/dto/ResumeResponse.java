package com.placement.resume.dto;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * Public-safe resume metadata returned by student and admin endpoints (internal storage paths omitted).
 */
@Getter
@Builder
public class ResumeResponse {

    private final Long id;
    private final Long studentId;
    private final String originalFilename;
    private final Long fileSize;
    private final String contentType;
    private final Integer versionNumber;
    private final boolean active;
    private final LocalDateTime uploadedAt;
}
