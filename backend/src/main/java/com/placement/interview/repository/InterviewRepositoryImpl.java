package com.placement.interview.repository;

import com.placement.common.util.CriteriaPageSupport;
import com.placement.interview.dto.InterviewSummaryResponse;
import com.placement.interview.entity.Interview;
import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewRecommendation;
import com.placement.interview.entity.InterviewStatus;
import com.placement.interview.entity.InterviewType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Path;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.lang.Nullable;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public class InterviewRepositoryImpl implements InterviewRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<InterviewSummaryResponse> findSummaryPage(
            @Nullable Specification<Interview> spec,
            Pageable pageable,
            boolean includeConfidentialDetails
    ) {
        return CriteriaPageSupport.findProjectedPage(
                entityManager,
                Interview.class,
                spec,
                pageable,
                (root, cb) -> {
                    Join<Object, Object> app = CriteriaPageSupport.getOrCreateJoin(root, "application", JoinType.INNER);
                    Join<Object, Object> student = CriteriaPageSupport.getOrCreateJoin(app, "student", JoinType.INNER);
                    Join<Object, Object> user = CriteriaPageSupport.getOrCreateJoin(student, "user", JoinType.INNER);
                    Join<Object, Object> drive = CriteriaPageSupport.getOrCreateJoin(app, "drive", JoinType.INNER);
                    Join<Object, Object> company = CriteriaPageSupport.getOrCreateJoin(drive, "company", JoinType.INNER);
                    Path<Object> feedback = root.get("feedback");
                    return List.of(
                            root.get("id"),
                            app.get("id"),
                            student.get("id"),
                            user.get("fullName"),
                            user.get("email"),
                            student.get("enrollmentNumber"),
                            drive.get("id"),
                            company.get("id"),
                            company.get("companyName"),
                            drive.get("jobTitle"),
                            root.get("roundName"),
                            root.get("roundNumber"),
                            root.get("interviewType"),
                            root.get("interviewMode"),
                            root.get("scheduledAt"),
                            root.get("durationMinutes"),
                            root.get("meetingLink"),
                            root.get("interviewLocation"),
                            root.get("interviewerName"),
                            root.get("status"),
                            feedback.get("submittedAt"),
                            feedback.get("overallScore"),
                            feedback.get("recommendation")
                    );
                },
                tuple -> {
                    boolean hasFeedback = tuple.get(20, LocalDateTime.class) != null;
                    return InterviewSummaryResponse.builder()
                            .id(tuple.get(0, Long.class))
                            .applicationId(tuple.get(1, Long.class))
                            .studentId(tuple.get(2, Long.class))
                            .studentName(tuple.get(3, String.class))
                            .studentEmail(tuple.get(4, String.class))
                            .enrollmentNumber(tuple.get(5, String.class))
                            .driveId(tuple.get(6, Long.class))
                            .companyId(tuple.get(7, Long.class))
                            .companyName(tuple.get(8, String.class))
                            .jobTitle(tuple.get(9, String.class))
                            .roundName(tuple.get(10, String.class))
                            .roundNumber(tuple.get(11, Integer.class))
                            .interviewType(tuple.get(12, InterviewType.class))
                            .interviewMode(tuple.get(13, InterviewMode.class))
                            .scheduledAt(tuple.get(14, LocalDateTime.class))
                            .durationMinutes(tuple.get(15, Integer.class))
                            .meetingLink(tuple.get(16, String.class))
                            .interviewLocation(tuple.get(17, String.class))
                            .interviewerName(tuple.get(18, String.class))
                            .status(tuple.get(19, InterviewStatus.class))
                            .feedbackSubmitted(includeConfidentialDetails && hasFeedback)
                            .interviewScore(includeConfidentialDetails && hasFeedback ? tuple.get(21, BigDecimal.class) : null)
                            .recommendation(includeConfidentialDetails && hasFeedback
                                    ? tuple.get(22, InterviewRecommendation.class)
                                    : null)
                            .build();
                }
        );
    }
}
