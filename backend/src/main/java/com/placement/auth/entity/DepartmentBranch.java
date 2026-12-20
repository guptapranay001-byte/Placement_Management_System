package com.placement.auth.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Locale;
import java.util.Optional;

/**
 * Canonical JECRC Foundation department branch codes supported across auth and student profiles.
 */
@Getter
@RequiredArgsConstructor
public enum DepartmentBranch {
    IT("IT", "Information Technology"),
    CSE("CSE", "Computer Science & Engineering"),
    AI("AI", "Artificial Intelligence"),
    ME("ME", "Mechanical Engineering"),
    CE("CE", "Civil Engineering"),
    ECE("ECE", "Electronics & Communication Engineering"),
    CSAI("CSAI", "Computer Science & Artificial Intelligence"),
    EE("EE", "Electrical Engineering");

    private final String code;
    private final String displayName;

    /**
     * Parses one of the approved JECRC Foundation branch tokens case-insensitively.
     */
    public static Optional<DepartmentBranch> fromCode(String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            return Optional.empty();
        }
        String normalized = rawCode.trim().toUpperCase(Locale.ROOT);
        for (DepartmentBranch value : values()) {
            if (value.code.equals(normalized)) {
                return Optional.of(value);
            }
        }
        return Optional.empty();
    }
}
