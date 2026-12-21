package com.placement.interview.dto;

import com.placement.interview.entity.InterviewMode;
import com.placement.interview.entity.InterviewType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class UpdateInterviewRequestValidationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void tearDownValidator() {
        if (validatorFactory != null) {
            validatorFactory.close();
        }
    }

    private UpdateInterviewRequest validRequestWithMeetingLink(String meetingLink) {
        UpdateInterviewRequest request = new UpdateInterviewRequest();
        request.setRoundName("Technical Round 1");
        request.setRoundNumber(1);
        request.setInterviewType(InterviewType.TECHNICAL);
        request.setInterviewMode(InterviewMode.ONLINE);
        request.setScheduledAt(LocalDateTime.of(2027, 5, 10, 10, 0));
        request.setDurationMinutes(45);
        request.setMeetingLink(meetingLink);
        request.setInterviewerName("Jane Doe");
        request.setInterviewerEmail("jane.doe@example.com");
        return request;
    }

    @Test
    void allowsValidHttpsMeetingLink() {
        Set<ConstraintViolation<UpdateInterviewRequest>> violations =
                validator.validate(validRequestWithMeetingLink("https://meet.google.com/abc-defg-hij"));
        assertThat(violations).isEmpty();
    }

    @Test
    void allowsValidHttpMeetingLink() {
        Set<ConstraintViolation<UpdateInterviewRequest>> violations =
                validator.validate(validRequestWithMeetingLink("http://localhost:8080/meeting/123"));
        assertThat(violations).isEmpty();
    }

    @Test
    void allowsNullAndEmptyMeetingLink() {
        assertThat(validator.validate(validRequestWithMeetingLink(null))).isEmpty();
        assertThat(validator.validate(validRequestWithMeetingLink(""))).isEmpty();
    }

    @Test
    void rejectsJavascriptMeetingLink() {
        Set<ConstraintViolation<UpdateInterviewRequest>> violations =
                validator.validate(validRequestWithMeetingLink("javascript:alert(1)"));
        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .contains("meetingLink");
    }

    @Test
    void rejectsDataMeetingLink() {
        Set<ConstraintViolation<UpdateInterviewRequest>> violations =
                validator.validate(validRequestWithMeetingLink("data:text/html,<script>alert(1)</script>"));
        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .contains("meetingLink");
    }

    @Test
    void rejectsHttpfooMeetingLink() {
        Set<ConstraintViolation<UpdateInterviewRequest>> violations =
                validator.validate(validRequestWithMeetingLink("httpfoo://evil.example/meet"));
        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .contains("meetingLink");
    }
}
