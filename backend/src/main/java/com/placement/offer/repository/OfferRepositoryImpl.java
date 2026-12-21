package com.placement.offer.repository;

import com.placement.common.util.CriteriaPageSupport;
import com.placement.offer.dto.OfferSummaryResponse;
import com.placement.offer.entity.Offer;
import com.placement.offer.entity.OfferStatus;
import com.placement.placement.entity.EmploymentType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.lang.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class OfferRepositoryImpl implements OfferRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<OfferSummaryResponse> findSummaryPage(
            @Nullable Specification<Offer> spec,
            Pageable pageable,
            LocalDateTime referenceTime
    ) {
        return CriteriaPageSupport.findProjectedPage(
                entityManager,
                Offer.class,
                spec,
                pageable,
                (root, cb) -> {
                    Join<Object, Object> app = CriteriaPageSupport.getOrCreateJoin(root, "application", JoinType.INNER);
                    Join<Object, Object> student = CriteriaPageSupport.getOrCreateJoin(app, "student", JoinType.INNER);
                    Join<Object, Object> user = CriteriaPageSupport.getOrCreateJoin(student, "user", JoinType.INNER);
                    Join<Object, Object> drive = CriteriaPageSupport.getOrCreateJoin(app, "drive", JoinType.INNER);
                    Join<Object, Object> company = CriteriaPageSupport.getOrCreateJoin(drive, "company", JoinType.INNER);
                    return List.of(
                            root.get("id"),
                            app.get("id"),
                            student.get("id"),
                            user.get("fullName"),
                            user.get("email"),
                            student.get("enrollmentNumber"),
                            drive.get("id"),
                            company.get("id"),
                            company.get("companyName"),
                            root.get("jobTitle"),
                            root.get("employmentType"),
                            root.get("workLocation"),
                            root.get("ctcLpa"),
                            root.get("offerReleaseDate"),
                            root.get("offerExpiryDate"),
                            root.get("expectedJoiningDate"),
                            root.get("status"),
                            root.get("offerLetterStorageKey"),
                            root.get("respondedAt")
                    );
                },
                tuple -> {
                    OfferStatus rawStatus = tuple.get(16, OfferStatus.class);
                    LocalDateTime expiry = tuple.get(14, LocalDateTime.class);
                    OfferStatus effectiveStatus = (rawStatus == OfferStatus.PENDING
                            && expiry != null
                            && referenceTime != null
                            && !referenceTime.isBefore(expiry))
                            ? OfferStatus.EXPIRED
                            : rawStatus;
                    String storageKey = tuple.get(17, String.class);
                    return OfferSummaryResponse.builder()
                            .id(tuple.get(0, Long.class))
                            .applicationId(tuple.get(1, Long.class))
                            .studentId(tuple.get(2, Long.class))
                            .studentName(tuple.get(3, String.class))
                            .studentEmail(tuple.get(4, String.class))
                            .enrollmentNumber(tuple.get(5, String.class))
                            .driveId(tuple.get(6, Long.class))
                            .companyId(tuple.get(7, Long.class))
                            .companyName(tuple.get(8, String.class))
                            .jobTitle(tuple.get(9, String.class))
                            .employmentType(tuple.get(10, EmploymentType.class))
                            .workLocation(tuple.get(11, String.class))
                            .ctcLpa(tuple.get(12, BigDecimal.class))
                            .offerReleaseDate(tuple.get(13, LocalDateTime.class))
                            .offerExpiryDate(expiry)
                            .expectedJoiningDate(tuple.get(15, LocalDate.class))
                            .status(effectiveStatus)
                            .offerLetterAvailable(storageKey != null && !storageKey.isBlank())
                            .respondedAt(tuple.get(18, LocalDateTime.class))
                            .build();
                }
        );
    }
}
