package com.placement.resume.entity;

import com.placement.student.entity.Student;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Metadata record for a versioned student PDF resume stored on the local filesystem.
 */
@Entity
@Table(
        name = "resumes",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_resumes_storage_key", columnNames = {"storage_key"}),
                @UniqueConstraint(name = "uk_resumes_student_version", columnNames = {"student_id", "version_number"})
        },
        indexes = {
                @Index(name = "idx_resumes_student_id", columnList = "student_id"),
                @Index(name = "idx_resumes_student_active", columnList = "student_id, is_active")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class Resume {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "storage_filename", nullable = false, length = 120)
    private String storageFilename;

    @Column(name = "storage_key", nullable = false, length = 255)
    private String storageKey;

    @Column(name = "file_size", nullable = false)
    private Long fileSize;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "version_number", nullable = false)
    private Integer versionNumber;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private LocalDateTime uploadedAt;

    @PrePersist
    protected void onCreate() {
        uploadedAt = LocalDateTime.now();
    }
}
