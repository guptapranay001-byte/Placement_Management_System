package com.placement.offer.entity;

import com.placement.application.entity.Application;
import com.placement.placement.entity.EmploymentType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Placement offer issued for a selected student application, tracking compensation breakdown,
 * release/expiry/joining dates, private offer-letter PDF metadata, and acceptance lifecycle.
 */
@Entity
@Table(
        name = "offers",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_offers_application_id", columnNames = {"application_id"}),
                @UniqueConstraint(name = "uk_offers_letter_storage_key", columnNames = {"offer_letter_storage_key"})
        },
        indexes = {
                @Index(name = "idx_offers_status", columnList = "status"),
                @Index(name = "idx_offers_status_responded_at", columnList = "status, responded_at"),
                @Index(name = "idx_offers_ctc_lpa", columnList = "ctc_lpa"),
                @Index(name = "idx_offers_release_date", columnList = "offer_release_date"),
                @Index(name = "idx_offers_expiry_date", columnList = "offer_expiry_date"),
                @Index(name = "idx_offers_status_expiry", columnList = "status, offer_expiry_date"),
                @Index(name = "idx_offers_employment_type", columnList = "employment_type")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class Offer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private Application application;

    @Column(name = "job_title", nullable = false, length = 200)
    private String jobTitle;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_type", nullable = false, length = 30)
    private EmploymentType employmentType;

    @Column(name = "work_location", nullable = false, length = 150)
    private String workLocation;

    @Column(name = "ctc_lpa", nullable = false, precision = 10, scale = 2)
    private BigDecimal ctcLpa;

    @Column(name = "base_salary", precision = 12, scale = 2)
    private BigDecimal baseSalary;

    @Column(name = "joining_bonus", precision = 12, scale = 2)
    private BigDecimal joiningBonus;

    @Column(name = "performance_bonus", precision = 12, scale = 2)
    private BigDecimal performanceBonus;

    @Column(name = "other_compensation_details", length = 1000)
    private String otherCompensationDetails;

    @Column(name = "offer_release_date")
    private LocalDateTime offerReleaseDate;

    @Column(name = "offer_expiry_date", nullable = false)
    private LocalDateTime offerExpiryDate;

    @Column(name = "expected_joining_date", nullable = false)
    private LocalDate expectedJoiningDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private OfferStatus status = OfferStatus.DRAFT;

    @Column(name = "offer_letter_storage_filename", length = 120)
    private String offerLetterStorageFilename;

    @Column(name = "offer_letter_storage_key", length = 255)
    private String offerLetterStorageKey;

    @Column(name = "offer_letter_original_filename", length = 255)
    private String offerLetterOriginalFilename;

    @Column(name = "offer_letter_content_type", length = 100)
    private String offerLetterContentType;

    @Column(name = "offer_letter_file_size")
    private Long offerLetterFileSize;

    @Column(name = "recruiter_remarks", length = 1000)
    private String recruiterRemarks;

    @Column(name = "student_response_remarks", length = 1000)
    private String studentResponseRemarks;

    @Column(name = "responded_at")
    private LocalDateTime respondedAt;

    @Column(name = "withdrawn_at")
    private LocalDateTime withdrawnAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
        if (status == null) {
            status = OfferStatus.DRAFT;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
        if (status == null) {
            status = OfferStatus.DRAFT;
        }
    }

    /**
     * An offer is expired if already transitioned to EXPIRED or if its PENDING window reached or passed expiry.
     */
    public boolean isExpiredAt(LocalDateTime referenceTime) {
        if (status == OfferStatus.EXPIRED) {
            return true;
        }
        return status == OfferStatus.PENDING
                && offerExpiryDate != null
                && referenceTime != null
                && !referenceTime.isBefore(offerExpiryDate);
    }

    /**
     * Effective status for reads and validation, avoiding stale PENDING displays before scheduler runs.
     */
    public OfferStatus effectiveStatus(LocalDateTime referenceTime) {
        return isExpiredAt(referenceTime) ? OfferStatus.EXPIRED : status;
    }
}
