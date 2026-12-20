package com.placement.interview.service;

import com.placement.application.entity.Application;
import com.placement.company.entity.Company;
import com.placement.interview.dto.*;
import com.placement.interview.entity.Interview;
import com.placement.interview.entity.InterviewFeedback;
import com.placement.placement.entity.PlacementDrive;
import com.placement.student.entity.Student;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Maps between interview DTOs and entities while protecting confidential interviewer feedback
 * and internal remarks from student views.
 */
@Component
public class InterviewMapper {

    public void applyScheduleFields(
            Interview interview,
            UpdateInterviewRequest request,
            String normalizedInterviewerEmail,
            String sanitizedMeetingLink,
            String sanitizedLocation
    ) {
        interview.setRoundName(request.getRoundName().trim());
        interview.setRoundNumber(request.getRoundNumber());
        interview.setInterviewType(request.getInterviewType());
        interview.setInterviewMode(request.getInterviewMode());
        interview.setScheduledAt(request.getScheduledAt());
        interview.setDurationMinutes(request.getDurationMinutes());
        interview.setMeetingLink(sanitizedMeetingLink);
        interview.setInterviewLocation(sanitizedLocation);
        interview.setInterviewerName(request.getInterviewerName().trim());
        interview.setInterviewerEmail(normalizedInterviewerEmail);
        if (request.getInternalRemarks() != null) {
            String trimmed = request.getInternalRemarks().trim();
            interview.setInternalRemarks(trimmed.isEmpty() ? null : trimmed);
        }
    }

    public void applyFeedback(Interview interview, InterviewFeedbackRequest request, Long actorUserId) {
        InterviewFeedback feedback = interview.getFeedback() != null
                ? interview.getFeedback()
                : new InterviewFeedback();

        feedback.setTechnicalRating(request.getTechnicalRating());
        feedback.setCommunicationRating(request.getCommunicationRating());
        feedback.setProblemSolvingRating(request.getProblemSolvingRating());
        feedback.setOverallScore(request.getOverallScore());
        feedback.setStrengths(request.getStrengths().trim());
        feedback.setAreasOfImprovement(blankToNull(request.getAreasOfImprovement()));
        feedback.setInterviewRemarks(blankToNull(request.getInterviewRemarks()));
        feedback.setRecommendation(request.getRecommendation());
        feedback.setSubmittedAt(LocalDateTime.now());
        feedback.setSubmittedByUserId(actorUserId);

        interview.setFeedback(feedback);
    }

    public InterviewResponse toResponse(Interview interview, boolean includeConfidentialDetails) {
        Application application = interview.getApplication();
        Student student = application.getStudent();
        PlacementDrive drive = application.getDrive();
        Company company = drive.getCompany();

        InterviewFeedback feedback = interview.getFeedback();
        boolean hasFeedback = hasSubmittedFeedback(feedback);

        return InterviewResponse.builder()
                .id(interview.getId())
                .applicationId(application.getId())
                .studentId(student.getId())
                .studentName(student.getUser().getFullName())
                .studentEmail(student.getUser().getEmail())
                .enrollmentNumber(student.getEnrollmentNumber())
                .driveId(drive.getId())
                .companyId(company.getId())
                .companyName(company.getCompanyName())
                .jobTitle(drive.getJobTitle())
                .roundName(interview.getRoundName())
                .roundNumber(interview.getRoundNumber())
                .interviewType(interview.getInterviewType())
                .interviewMode(interview.getInterviewMode())
                .scheduledAt(interview.getScheduledAt())
                .durationMinutes(interview.getDurationMinutes())
                .meetingLink(interview.getMeetingLink())
                .interviewLocation(interview.getInterviewLocation())
                .interviewerName(interview.getInterviewerName())
                .interviewerEmail(includeConfidentialDetails ? interview.getInterviewerEmail() : null)
                .status(interview.getStatus())
                .feedbackSubmitted(includeConfidentialDetails && hasFeedback)
                .interviewScore(includeConfidentialDetails && hasFeedback ? feedback.getOverallScore() : null)
                .feedback(includeConfidentialDetails && hasFeedback ? toFeedbackResponse(feedback) : null)
                .internalRemarks(includeConfidentialDetails ? interview.getInternalRemarks() : null)
                .createdAt(interview.getCreatedAt())
                .updatedAt(interview.getUpdatedAt())
                .build();
    }

    public InterviewSummaryResponse toSummaryResponse(Interview interview, boolean includeConfidentialDetails) {
        Application application = interview.getApplication();
        Student student = application.getStudent();
        PlacementDrive drive = application.getDrive();
        Company company = drive.getCompany();

        InterviewFeedback feedback = interview.getFeedback();
        boolean hasFeedback = hasSubmittedFeedback(feedback);

        return InterviewSummaryResponse.builder()
                .id(interview.getId())
                .applicationId(application.getId())
                .studentId(student.getId())
                .studentName(student.getUser().getFullName())
                .studentEmail(student.getUser().getEmail())
                .enrollmentNumber(student.getEnrollmentNumber())
                .driveId(drive.getId())
                .companyId(company.getId())
                .companyName(company.getCompanyName())
                .jobTitle(drive.getJobTitle())
                .roundName(interview.getRoundName())
                .roundNumber(interview.getRoundNumber())
                .interviewType(interview.getInterviewType())
                .interviewMode(interview.getInterviewMode())
                .scheduledAt(interview.getScheduledAt())
                .durationMinutes(interview.getDurationMinutes())
                .meetingLink(interview.getMeetingLink())
                .interviewLocation(interview.getInterviewLocation())
                .interviewerName(interview.getInterviewerName())
                .status(interview.getStatus())
                .feedbackSubmitted(includeConfidentialDetails && hasFeedback)
                .interviewScore(includeConfidentialDetails && hasFeedback ? feedback.getOverallScore() : null)
                .recommendation(includeConfidentialDetails && hasFeedback ? feedback.getRecommendation() : null)
                .build();
    }

    private InterviewFeedbackResponse toFeedbackResponse(InterviewFeedback feedback) {
        return InterviewFeedbackResponse.builder()
                .technicalRating(feedback.getTechnicalRating())
                .communicationRating(feedback.getCommunicationRating())
                .problemSolvingRating(feedback.getProblemSolvingRating())
                .overallScore(feedback.getOverallScore())
                .strengths(feedback.getStrengths())
                .areasOfImprovement(feedback.getAreasOfImprovement())
                .interviewRemarks(feedback.getInterviewRemarks())
                .recommendation(feedback.getRecommendation())
                .submittedAt(feedback.getSubmittedAt())
                .submittedByUserId(feedback.getSubmittedByUserId())
                .build();
    }

    private boolean hasSubmittedFeedback(InterviewFeedback feedback) {
        return feedback != null && feedback.getSubmittedAt() != null;
    }

    private String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
