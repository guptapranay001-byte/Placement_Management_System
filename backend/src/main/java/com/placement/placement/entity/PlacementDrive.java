package com.placement.placement.entity;

import com.placement.company.entity.Company;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Placement drive / recruitment opportunity linked to a verified {@link Company}.
 */
@Entity
@Table(
        name = "placement_drives",
        indexes = {
                @Index(name = "idx_drives_company_id", columnList = "company_id"),
                @Index(name = "idx_drives_status_window", columnList = "status, application_opening_date, application_closing_date"),
                @Index(name = "idx_drives_status_closing", columnList = "status, application_closing_date"),
                @Index(name = "idx_drives_work_mode", columnList = "work_mode"),
                @Index(name = "idx_drives_employment_type", columnList = "employment_type")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class PlacementDrive {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @Column(name = "job_title", nullable = false, length = 200)
    private String jobTitle;

    @Column(name = "job_description", nullable = false, length = 4000)
    private String jobDescription;

    @Column(name = "job_location", nullable = false, length = 150)
    private String jobLocation;

    @Enumerated(EnumType.STRING)
    @Column(name = "work_mode", nullable = false, length = 30)
    private WorkMode workMode;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_type", nullable = false, length = 30)
    private EmploymentType employmentType;

    @Column(name = "ctc_lpa", precision = 10, scale = 2)
    private BigDecimal ctcLpa;

    @Column(name = "stipend_monthly", precision = 10, scale = 2)
    private BigDecimal stipendMonthly;

    @Column(name = "salary_details", length = 500)
    private String salaryDetails;

    @Column(name = "min_cgpa", nullable = false, precision = 4, scale = 2)
    private BigDecimal minCgpa = BigDecimal.ZERO;

    @Column(name = "max_active_backlogs", nullable = false)
    private Integer maxActiveBacklogs = 0;

    @BatchSize(size = 25)
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "placement_drive_eligible_branches",
            joinColumns = @JoinColumn(name = "drive_id"),
            indexes = {
                    @Index(name = "idx_drive_branches_branch_drive", columnList = "branch, drive_id")
            }
    )
    @Column(name = "branch", nullable = false, length = 100)
    private Set<String> eligibleBranches = new LinkedHashSet<>();

    @BatchSize(size = 25)
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "placement_drive_graduation_years",
            joinColumns = @JoinColumn(name = "drive_id"),
            indexes = {
                    @Index(name = "idx_drive_years_year_drive", columnList = "graduation_year, drive_id")
            }
    )
    @Column(name = "graduation_year", nullable = false)
    private Set<Integer> eligibleGraduationYears = new LinkedHashSet<>();

    @BatchSize(size = 25)
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "placement_drive_required_skills",
            joinColumns = @JoinColumn(name = "drive_id")
    )
    @Column(name = "skill_name", nullable = false, length = 80)
    private Set<String> requiredSkills = new LinkedHashSet<>();

    @Column(name = "vacancies", nullable = false)
    private Integer vacancies;

    @Column(name = "application_opening_date", nullable = false)
    private LocalDateTime applicationOpeningDate;

    @Column(name = "application_closing_date", nullable = false)
    private LocalDateTime applicationClosingDate;

    @Column(name = "selection_process", length = 1000)
    private String selectionProcess;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private DriveStatus status = DriveStatus.DRAFT;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public boolean isApplicationWindowOpen(LocalDateTime now) {
        return status == DriveStatus.OPEN
                && applicationOpeningDate != null
                && applicationClosingDate != null
                && !now.isBefore(applicationOpeningDate)
                && !now.isAfter(applicationClosingDate);
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
        applyDefaults();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
        applyDefaults();
    }

    private void applyDefaults() {
        if (minCgpa == null) {
            minCgpa = BigDecimal.ZERO;
        }
        if (maxActiveBacklogs == null) {
            maxActiveBacklogs = 0;
        }
        if (status == null) {
            status = DriveStatus.DRAFT;
        }
    }
}
