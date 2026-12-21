package com.placement.student.repository;

import com.placement.common.util.CriteriaPageSupport;
import com.placement.student.dto.StudentSummaryResponse;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.lang.Nullable;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public class StudentRepositoryImpl implements StudentRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<StudentSummaryResponse> findSummaryPage(@Nullable Specification<Student> spec, Pageable pageable) {
        return CriteriaPageSupport.findProjectedPage(
                entityManager,
                Student.class,
                spec,
                pageable,
                (root, cb) -> {
                    Join<Object, Object> user = CriteriaPageSupport.getOrCreateJoin(root, "user", JoinType.INNER);
                    return List.of(
                            root.get("id"),
                            user.get("id"),
                            user.get("fullName"),
                            user.get("email"),
                            root.get("enrollmentNumber"),
                            root.get("collegeName"),
                            root.get("course"),
                            root.get("branch"),
                            root.get("currentSemester"),
                            root.get("graduationYear"),
                            root.get("cgpa"),
                            root.get("activeBacklogs"),
                            root.get("verificationStatus"),
                            root.get("placementStatus"),
                            root.get("profileCompletionPercentage"),
                            root.get("updatedAt")
                    );
                },
                tuple -> StudentSummaryResponse.builder()
                        .id(tuple.get(0, Long.class))
                        .userId(tuple.get(1, Long.class))
                        .fullName(tuple.get(2, String.class))
                        .email(tuple.get(3, String.class))
                        .enrollmentNumber(tuple.get(4, String.class))
                        .collegeName(tuple.get(5, String.class))
                        .course(tuple.get(6, String.class))
                        .branch(tuple.get(7, String.class))
                        .currentSemester(tuple.get(8, Integer.class))
                        .graduationYear(tuple.get(9, Integer.class))
                        .cgpa(tuple.get(10, BigDecimal.class))
                        .activeBacklogs(tuple.get(11, Integer.class))
                        .verificationStatus(tuple.get(12, VerificationStatus.class))
                        .placementStatus(tuple.get(13, PlacementStatus.class))
                        .profileCompletionPercentage(tuple.get(14, Integer.class))
                        .updatedAt(tuple.get(15, LocalDateTime.class))
                        .build()
        );
    }
}
