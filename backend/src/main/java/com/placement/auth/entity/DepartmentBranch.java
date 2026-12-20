package com.placement.auth.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Canonical JECRC Foundation department branch codes supported across auth, admin scope, and student profiles.
 */
@Getter
@RequiredArgsConstructor
public enum DepartmentBranch {
    CSE("CSE", "Computer Science & Engineering"),
    IT("IT", "Information Technology"),
    CSAI("CSAI", "Computer Science & Artificial Intelligence"),
    ME("ME", "Mechanical Engineering"),
    CE("CE", "Civil Engineering"),
    EE("EE", "Electrical Engineering"),
    AIDS("AIDS", "Artificial Intelligence & Data Science"),
    ECE("ECE", "Electronics & Communication Engineering");

    private final String code;
    private final String displayName;

    /**
     * Returns a comma-separated display string of all approved branch codes.
     */
    public static String allowedCodesDisplay() {
        return Arrays.stream(values())
                .map(DepartmentBranch::getCode)
                .collect(Collectors.joining(", "));
    }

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
