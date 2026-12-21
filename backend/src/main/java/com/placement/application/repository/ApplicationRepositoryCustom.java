package com.placement.application.repository;

import com.placement.application.dto.ApplicationSummaryResponse;
import com.placement.application.entity.Application;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.lang.Nullable;

public interface ApplicationRepositoryCustom {

    Page<ApplicationSummaryResponse> findSummaryPage(
            @Nullable Specification<Application> spec,
            Pageable pageable,
            boolean includeInternalRemarks
    );
}
