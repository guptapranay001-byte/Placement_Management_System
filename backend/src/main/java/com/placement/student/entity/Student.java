package com.placement.student.entity;

import com.placement.auth.entity.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Core student profile storing personal, college academic, skill, certification, and placement metadata.
 */
@Entity
@Table(
        name = "students",
        indexes = {
                @Index(name = "idx_students_branch_grad", columnList = "branch, graduation_year"),
                @Index(name = "idx_students_graduation_year", columnList = "graduation_year"),
                @Index(name = "idx_students_verification_status", columnList = "verification_status"),
                @Index(name = "idx_students_placement_status", columnList = "placement_status")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class Student {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    // Personal Information
    @Column(length = 20)
    private String phone;

    @Column(name = "alternate_phone", length = 20)
    private String alternatePhone;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private Gender gender;

    @Column(length = 255)
    private String address;

    @Column(length = 100)
    private String city;

    @Column(length = 100)
    private String state;

    @Column(length = 15)
    private String pincode;

    @Column(name = "linkedin_url", length = 300)
    private String linkedinUrl;

    @Column(name = "github_url", length = 300)
    private String githubUrl;

    @Column(name = "portfolio_url", length = 300)
    private String portfolioUrl;

    @Column(length = 1000)
    private String bio;

    // College Academic Details
    @Column(name = "college_name", nullable = false, length = 200)
    private String collegeName;

    @Column(nullable = false, length = 80)
    private String course;

    @Column(nullable = false, length = 100)
    private String branch;

    @Column(name = "enrollment_number", nullable = false, unique = true, length = 60)
    private String enrollmentNumber;

    @Column(name = "current_semester", nullable = false)
    private Integer currentSemester;

    @Column(name = "graduation_year", nullable = false)
    private Integer graduationYear;

    @Column(nullable = false, precision = 4, scale = 2)
    private BigDecimal cgpa = BigDecimal.ZERO;

    @Column(name = "active_backlogs", nullable = false)
    private Integer activeBacklogs = 0;

    @Column(name = "total_backlogs", nullable = false)
    private Integer totalBacklogs = 0;

    // Skills & Certifications
    @BatchSize(size = 25)
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "student_skills", joinColumns = @JoinColumn(name = "student_id"))
    @Column(name = "skill_name", nullable = false, length = 80)
    private Set<String> skills = new LinkedHashSet<>();

    @BatchSize(size = 25)
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "student_certifications", joinColumns = @JoinColumn(name = "student_id"))
    @OrderColumn(name = "sort_order")
    private List<StudentCertification> certifications = new ArrayList<>();

    // Prior Education Details
    @OneToOne(mappedBy = "student", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private AcademicRecord academicRecord;

    // Verification, Placement & Completion Tracking
    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 30)
    private VerificationStatus verificationStatus = VerificationStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(name = "placement_status", nullable = false, length = 30)
    private PlacementStatus placementStatus = PlacementStatus.UNPLACED;

    @Column(name = "verification_remarks", length = 500)
    private String verificationRemarks;

    @Column(name = "profile_completion_percentage", nullable = false)
    private Integer profileCompletionPercentage = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public void attachAcademicRecord(AcademicRecord record) {
        this.academicRecord = record;
        if (record != null) {
            record.setStudent(this);
        }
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
        if (cgpa == null) {
            cgpa = BigDecimal.ZERO;
        }
        if (activeBacklogs == null) {
            activeBacklogs = 0;
        }
        if (totalBacklogs == null) {
            totalBacklogs = 0;
        }
        if (verificationStatus == null) {
            verificationStatus = VerificationStatus.PENDING;
        }
        if (placementStatus == null) {
            placementStatus = PlacementStatus.UNPLACED;
        }
        if (profileCompletionPercentage == null) {
            profileCompletionPercentage = 0;
        }
    }
}
