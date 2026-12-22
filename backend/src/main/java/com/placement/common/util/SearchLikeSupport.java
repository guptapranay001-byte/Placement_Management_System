package com.placement.common.util;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;

import java.util.Locale;

/**
 * Shared SQL LIKE wildcard-escaping helper for case-insensitive substring searches.
 */
public final class SearchLikeSupport {

    public static final char ESCAPE_CHAR = '\\';

    private SearchLikeSupport() {
    }

    /**
     * Converts a raw user search string into a lower-cased {@code %...%} SQL LIKE pattern
     * with literal {@code \}, {@code %}, and {@code _} characters escaped using {@link #ESCAPE_CHAR}.
     * Returns {@code null} when the input is null or blank.
     */
    public static String toContainsPattern(String rawSearch) {
        if (rawSearch == null || rawSearch.isBlank()) {
            return null;
        }
        String normalized = rawSearch.trim().toLowerCase(Locale.ROOT);
        StringBuilder pattern = new StringBuilder(normalized.length() + 4);
        pattern.append('%');
        for (int i = 0; i < normalized.length(); i++) {
            char ch = normalized.charAt(i);
            if (ch == ESCAPE_CHAR || ch == '%' || ch == '_') {
                pattern.append(ESCAPE_CHAR);
            }
            pattern.append(ch);
        }
        pattern.append('%');
        return pattern.toString();
    }

    /**
     * Builds a case-insensitive {@code LIKE ... ESCAPE '\'} predicate using an escaped pattern.
     */
    public static Predicate likeIgnoreCase(CriteriaBuilder cb, Expression<String> path, String escapedPattern) {
        return cb.like(cb.lower(path), escapedPattern, ESCAPE_CHAR);
    }
}
