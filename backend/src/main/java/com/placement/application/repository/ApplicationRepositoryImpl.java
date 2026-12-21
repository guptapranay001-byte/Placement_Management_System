package com.placement.application.repository;

import com.placement.application.dto.ApplicationSummaryResponse;
import com.placement.application.entity.Application;
import com.placement.application.entity.ApplicationStatus;
import com.placement.common.util.CriteriaPageSupport;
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

public class ApplicationRepositoryImpl implements ApplicationRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<ApplicationSummaryResponse> findSummaryPage(
            @Nullable Specification<Application> spec,
            Pageable pageable,
            boolean includeInternalRemarks
    ) {
        return CriteriaPageSupport.findProjectedPage(
                entityManager,
                Application.class,
                spec,
                pageable,
                (root, cb) -> {
                    Join<Object, Object> student = CriteriaPageSupport.getOrCreateJoin(root, "student", JoinType.INNER);
                    Join<Object, Object> user = CriteriaPageSupport.getOrCreateJoin(student, "user", JoinType.INNER);
                    Join<Object, Object> drive = CriteriaPageSupport.getOrCreateJoin(root, "drive", JoinType.INNER);
                    Join<Object, Object> company = CriteriaPageSupport.getOrCreateJoin(drive, "company", JoinType.INNER);
                    Join<Object, Object> resume = CriteriaPageSupport.getOrCreateJoin(root, "resume", JoinType.LEFT);
                    return List.of(
                            root.get("id"),
                            student.get("id"),
                            user.get("fullName"),
                            user.get("email"),
                            student.get("enrollmentNumber"),
                            student.get("branch"),
                            student.get("graduationYear"),
                            student.get("cgpa"),
                            student.get("activeBacklogs"),
                            drive.get("id"),
                            company.get("id"),
                            company.get("companyName"),
                            drive.get("jobTitle"),
                            root.get("status"),
                            root.get("appliedAt"),
                            root.get("updatedAt"),
                            root.get("withdrawnAt"),
                            resume.get("id"),
                            resume.get("originalFilename"),
                            root.get("remarks"),
                            root.get("rejectionReason")
                    );
                },
                tuple -> {
                    Long resumeId = tuple.get(17, Long.class);
                    return ApplicationSummaryResponse.builder()
                            .id(tuple.get(0, Long.class))
                            .studentId(tuple.get(1, Long.class))
                            .studentName(tuple.get(2, String.class))
                            .studentEmail(tuple.get(3, String.class))
                            .enrollmentNumber(tuple.get(4, String.class))
                            .branch(tuple.get(5, String.class))
                            .graduationYear(tuple.get(6, Integer.class))
                            .cgpa(tuple.get(7, BigDecimal.class))
                            .activeBacklogs(tuple.get(8, Integer.class))
                            .driveId(tuple.get(9, Long.class))
                            .companyId(tuple.get(10, Long.class))
                            .companyName(tuple.get(11, String.class))
                            .jobTitle(tuple.get(12, String.class))
                            .status(tuple.get(13, ApplicationStatus.class))
                            .appliedAt(tuple.get(14, LocalDateTime.class))
                            .updatedAt(tuple.get(15, LocalDateTime.class))
                            .withdrawnAt(tuple.get(16, LocalDateTime.class))
                            .resumeAvailable(resumeId != null)
                            .resumeId(resumeId)
                            .resumeOriginalFilename(tuple.get(18, String.class))
                            .remarks(includeInternalRemarks ? tuple.get(19, String.class) : null)
                            .rejectionReason(tuple.get(20, String.class))
                            .build();
                }
        );
    }
}
