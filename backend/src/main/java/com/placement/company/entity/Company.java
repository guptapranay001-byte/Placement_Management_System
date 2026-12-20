package com.placement.company.entity;

import com.placement.auth.entity.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Core company entity linked 1:1 with a {@link User} account of role {@code COMPANY}.
 */
@Entity
@Table(
        name = "companies",
        indexes = {
                @Index(name = "idx_companies_verification_status", columnList = "verification_status"),
                @Index(name = "idx_companies_industry", columnList = "industry"),
                @Index(name = "idx_companies_location", columnList = "location")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "company_name", nullable = false, unique = true, length = 200)
    private String companyName;

    @Column(nullable = false, length = 120)
    private String industry;

    @Column(length = 255)
    private String website;

    @Column(length = 2000)
    private String description;

    @Column(nullable = false, length = 150)
    private String location;

    @Enumerated(EnumType.STRING)
    @Column(name = "company_size", nullable = false, length = 30)
    private CompanySize companySize;

    @Column(name = "contact_email", nullable = false, length = 255)
    private String contactEmail;

    @Column(name = "contact_number", length = 20)
    private String contactNumber;

    @Column(name = "logo_url", length = 500)
    private String logoUrl;

    @Embedded
    private RecruiterInfo recruiterInfo;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 30)
    private CompanyVerificationStatus verificationStatus = CompanyVerificationStatus.PENDING;

    @Column(name = "verification_remarks", length = 500)
    private String verificationRemarks;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @Column(name = "verified_by_user_id")
    private Long verifiedByUserId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
        if (verificationStatus == null) {
            verificationStatus = CompanyVerificationStatus.PENDING;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
        if (verificationStatus == null) {
            verificationStatus = CompanyVerificationStatus.PENDING;
        }
    }
}
