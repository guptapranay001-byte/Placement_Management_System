package com.placement.auth.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "users",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_users_google_subject", columnNames = "google_subject_id")
        },
        indexes = {
                @Index(name = "idx_users_role_branch", columnList = "role, branch"),
                @Index(name = "idx_users_role_enabled_created", columnList = "role, enabled, created_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String fullName;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "google_subject_id", length = 255)
    private String googleSubjectId;

    @JsonIgnore
    @Column(nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserRole role;

    @Enumerated(EnumType.STRING)
    @Column(length = 40)
    private Institution institution;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private DepartmentBranch branch;

    private boolean enabled = true;

    @Column(nullable = false)
    private boolean emailVerified = true;

    private LocalDateTime emailVerifiedAt;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }
}
