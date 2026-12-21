package com.placement.application.entity;

import com.placement.placement.entity.PlacementDrive;
import com.placement.resume.entity.Resume;
import com.placement.student.entity.Student;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDateTime;

/**
 * Tracks a student's application to a placement drive, attached active resume snapshot,
 * review status progression, remarks, rejection details, and withdrawal timestamp.
 */
@Entity
@Table(
        name = "applications",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_applications_student_drive", columnNames = {"student_id", "drive_id"})
        },
        indexes = {
                @Index(name = "idx_applications_student_id", columnList = "student_id"),
                @Index(name = "idx_applications_drive_id", columnList = "drive_id"),
                @Index(name = "idx_applications_resume_id", columnList = "resume_id"),
                @Index(name = "idx_applications_status", columnList = "status"),
                @Index(name = "idx_applications_applied_at", columnList = "applied_at"),
                @Index(name = "idx_applications_drive_status", columnList = "drive_id, status"),
                @Index(name = "idx_applications_student_applied_at", columnList = "student_id, applied_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class Application {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "drive_id", nullable = false)
    private PlacementDrive drive;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resume_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Resume resume;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ApplicationStatus status = ApplicationStatus.APPLIED;

    @Column(name = "remarks", length = 1000)
    private String remarks;

    @Column(name = "rejection_reason", length = 1000)
    private String rejectionReason;

    @Column(name = "applied_at", nullable = false, updatable = false)
    private LocalDateTime appliedAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "withdrawn_at")
    private LocalDateTime withdrawnAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        appliedAt = now;
        updatedAt = now;
        if (status == null) {
            status = ApplicationStatus.APPLIED;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
        if (status == null) {
            status = ApplicationStatus.APPLIED;
        }
    }
}
