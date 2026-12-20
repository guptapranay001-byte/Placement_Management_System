package com.placement.common.util;

import java.util.Locale;

/**
 * Utility for normalizing user email addresses consistently across auth and lookup paths.
 */
public final class EmailNormalizer {

    private EmailNormalizer() {
    }

    public static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
