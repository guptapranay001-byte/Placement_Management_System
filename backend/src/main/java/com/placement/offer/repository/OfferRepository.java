package com.placement.offer.repository;

import com.placement.offer.entity.Offer;
import com.placement.offer.entity.OfferStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.lang.Nullable;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OfferRepository
        extends JpaRepository<Offer, Long>, JpaSpecificationExecutor<Offer>, OfferRepositoryCustom {

    @Override
    @EntityGraph(attributePaths = {
            "application",
            "application.student",
            "application.student.user",
            "application.student.academicRecord",
            "application.drive",
            "application.drive.company"
    })
    Page<Offer> findAll(@Nullable Specification<Offer> spec, Pageable pageable);

    @EntityGraph(attributePaths = {
            "application",
            "application.student",
            "application.student.user",
            "application.student.academicRecord",
            "application.drive",
            "application.drive.company"
    })
    Optional<Offer> findDetailedById(Long id);

    boolean existsByApplicationId(Long applicationId);

    boolean existsByApplicationStudentIdAndStatusIn(Long studentId, Collection<OfferStatus> statuses);

    boolean existsByApplicationStudentIdAndStatus(Long studentId, OfferStatus status);

    List<Offer> findAllByApplicationStudentIdAndStatusAndIdNot(
            Long studentId,
            OfferStatus status,
            Long excludedOfferId
    );

    @Query("select o.application.student.id from Offer o where o.id = :offerId")
    Optional<Long> findStudentIdByOfferId(@Param("offerId") Long offerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Offer o where o.id = :offerId")
    Optional<Offer> lockOfferById(@Param("offerId") Long offerId);

    @Query("""
            select o.id from Offer o
             where o.status = com.placement.offer.entity.OfferStatus.PENDING
               and o.offerExpiryDate <= :now
             order by o.application.student.id asc, o.id asc
            """)
    List<Long> findPendingOfferIdsDueForExpiry(@Param("now") LocalDateTime now);

    @EntityGraph(attributePaths = {
            "application",
            "application.student",
            "application.student.user",
            "application.drive",
            "application.drive.company",
            "application.drive.company.user"
    })
    @Query("""
            select o from Offer o
             where o.status = com.placement.offer.entity.OfferStatus.PENDING
               and o.offerExpiryDate <= :now
            """)
    List<Offer> findPendingOffersDueForExpiry(@Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Offer o
               set o.status = com.placement.offer.entity.OfferStatus.EXPIRED,
                   o.updatedAt = :now
             where o.status = com.placement.offer.entity.OfferStatus.PENDING
               and o.offerExpiryDate <= :now
            """)
    int expireOverduePendingOffers(@Param("now") LocalDateTime now);
}
