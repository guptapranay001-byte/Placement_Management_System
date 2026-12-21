package com.placement.interview.repository;

import com.placement.interview.dto.InterviewSummaryResponse;
import com.placement.interview.entity.Interview;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.lang.Nullable;

public interface InterviewRepositoryCustom {

    Page<InterviewSummaryResponse> findSummaryPage(
            @Nullable Specification<Interview> spec,
            Pageable pageable,
            boolean includeConfidentialDetails
    );
}
