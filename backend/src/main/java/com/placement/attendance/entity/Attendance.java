package com.placement.attendance.entity;

import com.placement.application.entity.Application;
import com.placement.auth.entity.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Records whether an applicant appeared for a placement drive. Student and PlacementDrive
 * associations are derived cleanly through the referenced {@link Application}.
 */
@Entity
@Table(
        name = "attendance",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_attendance_application_id", columnNames = {"application_id"})
        },
        indexes = {
                @Index(name = "idx_attendance_status", columnList = "attendance_status"),
                @Index(name = "idx_attendance_marked_by", columnList = "marked_by_user_id"),
                @Index(name = "idx_attendance_created_at", columnList = "created_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class Attendance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private Application application;

    @Enumerated(EnumType.STRING)
    @Column(name = "attendance_status", nullable = false, length = 20)
    private AttendanceStatus attendanceStatus;

    @Column(name = "remarks", length = 500)
    private String remarks;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "marked_by_user_id", nullable = false)
    private User markedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = createdAt != null ? createdAt : LocalDateTime.now();
        createdAt = now;
        updatedAt = updatedAt != null ? updatedAt : now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
