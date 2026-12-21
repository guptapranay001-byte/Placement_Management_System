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
}
