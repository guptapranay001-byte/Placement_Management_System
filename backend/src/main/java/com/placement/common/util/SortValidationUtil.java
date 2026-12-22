package com.placement.common.util;

import com.placement.common.exception.BadRequestException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;

/**
 * Shared sort-property allowlist validation helper for pageable endpoints.
 */
public final class SortValidationUtil {

    private SortValidationUtil() {
    }

    public static void validateSort(Pageable pageable, Set<String> allowedProperties, String allowedList) {
        validateOffset(pageable);
        if (pageable == null || pageable.getSort().isUnsorted()) {
            return;
        }
        for (Sort.Order order : pageable.getSort()) {
            String property = order.getProperty();
            if (!allowedProperties.contains(property)) {
                throw new BadRequestException(
                        "Unsupported sort field '" + property + "'. Allowed fields: " + allowedList
                );
            }
        }
    }

    public static int validateOffset(Pageable pageable) {
        if (pageable == null || pageable.isUnpaged()) {
            return 0;
        }
        long offset = pageable.getOffset();
        if (offset < 0 || offset > Integer.MAX_VALUE) {
            throw new BadRequestException("Requested page offset exceeds maximum supported range");
        }
        return (int) offset;
    }
}
