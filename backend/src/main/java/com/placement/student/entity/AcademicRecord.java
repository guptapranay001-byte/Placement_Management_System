package com.placement.student.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Prior and foundational education details linked 1:1 with {@link Student}.
 */
@Entity
@Table(name = "academic_records")
@Getter
@Setter
@NoArgsConstructor
public class AcademicRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, unique = true)
    private Student student;

    @Column(name = "tenth_school", length = 200)
    private String tenthSchool;

    @Column(name = "tenth_board", length = 100)
    private String tenthBoard;

    @Column(name = "tenth_passing_year")
    private Integer tenthPassingYear;

    @Column(name = "tenth_percentage", precision = 5, scale = 2)
    private BigDecimal tenthPercentage;

    @Column(name = "twelfth_school", length = 200)
    private String twelfthSchool;

    @Column(name = "twelfth_board", length = 100)
    private String twelfthBoard;

    @Column(name = "twelfth_passing_year")
    private Integer twelfthPassingYear;

    @Column(name = "twelfth_percentage", precision = 5, scale = 2)
    private BigDecimal twelfthPercentage;

    @Column(name = "diploma_institution", length = 200)
    private String diplomaInstitution;

    @Column(name = "diploma_branch", length = 100)
    private String diplomaBranch;

    @Column(name = "diploma_passing_year")
    private Integer diplomaPassingYear;

    @Column(name = "diploma_percentage", precision = 5, scale = 2)
    private BigDecimal diplomaPercentage;

    @Column(name = "total_credits", precision = 6, scale = 2)
    private BigDecimal totalCredits;

    @Column(name = "gap_years", nullable = false)
    private Integer gapYears = 0;

    @Column(length = 1000)
    private String achievements;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    protected void onSaveOrUpdate() {
        if (gapYears == null) {
            gapYears = 0;
        }
        updatedAt = LocalDateTime.now();
    }
}
