package com.placement.resume.service;

import com.placement.resume.dto.ResumeResponse;
import com.placement.resume.dto.ResumeVersionHistoryResponse;
import com.placement.resume.entity.Resume;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Maps {@link Resume} entities to public response DTOs without exposing filesystem paths.
 */
@Component
public class ResumeMapper {

    public ResumeResponse toResponse(Resume resume) {
        return ResumeResponse.builder()
                .id(resume.getId())
                .studentId(resume.getStudent().getId())
                .originalFilename(resume.getOriginalFilename())
                .fileSize(resume.getFileSize())
                .contentType(resume.getContentType())
                .versionNumber(resume.getVersionNumber())
                .active(resume.isActive())
                .uploadedAt(resume.getUploadedAt())
                .build();
    }

    public ResumeVersionHistoryResponse toHistoryResponse(Long studentId, List<Resume> resumes) {
        List<ResumeResponse> versions = resumes.stream()
                .map(this::toResponse)
                .toList();
        Integer activeVersion = resumes.stream()
                .filter(Resume::isActive)
                .map(Resume::getVersionNumber)
                .findFirst()
                .orElse(null);

        return ResumeVersionHistoryResponse.builder()
                .studentId(studentId)
                .activeVersionNumber(activeVersion)
                .totalVersions(versions.size())
                .versions(versions)
                .build();
    }
}
