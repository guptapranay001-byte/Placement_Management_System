package com.placement.offer.repository;

import com.placement.offer.dto.OfferSummaryResponse;
import com.placement.offer.entity.Offer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.lang.Nullable;

import java.time.LocalDateTime;

public interface OfferRepositoryCustom {

    Page<OfferSummaryResponse> findSummaryPage(
            @Nullable Specification<Offer> spec,
            Pageable pageable,
            LocalDateTime referenceTime
    );
}
