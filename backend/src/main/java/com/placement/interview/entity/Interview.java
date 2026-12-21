package com.placement.interview.entity;

import com.placement.application.entity.Application;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Interview round scheduled for a student's placement drive application, including mode details,
 * status lifecycle, confidential feedback, score, and internal remarks.
 */
@Entity
@Table(
        name = "interviews",
        indexes = {
                @Index(name = "idx_interviews_application_id", columnList = "application_id"),
                @Index(name = "idx_interviews_status", columnList = "status"),
                @Index(name = "idx_interviews_scheduled_at", columnList = "scheduled_at"),
                @Index(name = "idx_interviews_type_mode", columnList = "interview_type, interview_mode"),
                @Index(name = "idx_interviews_app_round_status", columnList = "application_id, round_number, status"),
                @Index(name = "idx_interviews_status_scheduled_at", columnList = "status, scheduled_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class Interview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private Application application;

    @Column(name = "round_name", nullable = false, length = 150)
    private String roundName;

    @Column(name = "round_number", nullable = false)
    private Integer roundNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "interview_type", nullable = false, length = 30)
    private InterviewType interviewType;

    @Enumerated(EnumType.STRING)
    @Column(name = "interview_mode", nullable = false, length = 20)
    private InterviewMode interviewMode;

    @Column(name = "scheduled_at", nullable = false)
    private LocalDateTime scheduledAt;

    @Column(name = "duration_minutes", nullable = false)
    private Integer durationMinutes;

    @Column(name = "meeting_link", length = 500)
    private String meetingLink;

    @Column(name = "interview_location", length = 300)
    private String interviewLocation;

    @Column(name = "interviewer_name", nullable = false, length = 150)
    private String interviewerName;

    @Column(name = "interviewer_email", nullable = false, length = 255)
    private String interviewerEmail;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private InterviewStatus status = InterviewStatus.SCHEDULED;

    @Embedded
    private InterviewFeedback feedback;

    @Column(name = "internal_remarks", length = 1000)
    private String internalRemarks;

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
            status = InterviewStatus.SCHEDULED;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
        if (status == null) {
            status = InterviewStatus.SCHEDULED;
        }
    }
}
