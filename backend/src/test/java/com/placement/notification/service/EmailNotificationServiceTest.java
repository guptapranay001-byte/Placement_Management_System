package com.placement.notification.service;

import com.placement.config.NotificationProperties;
import com.placement.notification.entity.NotificationType;
import com.placement.notification.event.EmailNotificationPayload;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailNotificationServiceTest {

    @Mock
    private ObjectProvider<JavaMailSender> mailSenderProvider;
    @Mock
    private JavaMailSender mailSender;

    private NotificationProperties notificationProperties;
    private EmailNotificationService emailNotificationService;

    @BeforeEach
    void setUp() {
        notificationProperties = new NotificationProperties();
        NotificationEmailTemplateBuilder templateBuilder = new NotificationEmailTemplateBuilder(notificationProperties);
        emailNotificationService = new EmailNotificationService(
                notificationProperties,
                mailSenderProvider,
                templateBuilder
        );
    }

    @Test
    void whenEmailDisabled_skipsDeliveryWithoutTouchingMailSender() {
        notificationProperties.getEmail().setEnabled(false);
        ReflectionTestUtils.setField(emailNotificationService, "mailHost", "smtp.example.com");

        int sent = emailNotificationService.sendNotificationEmails(List.of(samplePayload()));

        assertThat(sent).isZero();
        verifyNoInteractions(mailSenderProvider, mailSender);
    }

    @Test
    void whenMailHostMissing_skipsGracefullyEvenIfEnabled() {
        notificationProperties.getEmail().setEnabled(true);
        ReflectionTestUtils.setField(emailNotificationService, "mailHost", "");

        int sent = emailNotificationService.sendNotificationEmails(List.of(samplePayload()));

        assertThat(sent).isZero();
        verifyNoInteractions(mailSenderProvider, mailSender);
    }

    @Test
    void whenEmailEnabledAndConfigured_sendsEscapedHtmlEmail() throws Exception {
        notificationProperties.getEmail().setEnabled(true);
        notificationProperties.getEmail().setFrontendBaseUrl("http://localhost:5173");
        ReflectionTestUtils.setField(emailNotificationService, "mailHost", "smtp.example.com");

        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

        EmailNotificationPayload payload = new EmailNotificationPayload(
                "ishita@college.edu",
                "Ishita <script>alert(1)</script>",
                NotificationType.INTERVIEW_SCHEDULED,
                "Interview Scheduled",
                "Round 1 scheduled tomorrow.",
                "/student/interviews/5",
                "INTERVIEW",
                5L
        );

        int sent = emailNotificationService.sendNotificationEmails(List.of(payload));

        assertThat(sent).isEqualTo(1);
        verify(mailSender).send(mimeMessage);
        String body = (String) mimeMessage.getContent();
        assertThat(body).contains("http://localhost:5173/student/interviews/5");
        assertThat(body).doesNotContain("<script>");
    }

    @Test
    void whenSmtpFails_logsAndReturnsPartialOrZeroWithoutThrowing() {
        notificationProperties.getEmail().setEnabled(true);
        ReflectionTestUtils.setField(emailNotificationService, "mailHost", "smtp.example.com");

        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);
        doThrow(new MailSendException("SMTP server unreachable")).when(mailSender).send(any(MimeMessage.class));

        int sent = emailNotificationService.sendNotificationEmails(List.of(samplePayload()));

        assertThat(sent).isZero();
        verify(mailSender).send(any(MimeMessage.class));
    }

    private EmailNotificationPayload samplePayload() {
        return new EmailNotificationPayload(
                "ishita@college.edu",
                "Ishita Verma",
                NotificationType.APPLICATION_SUBMITTED,
                "Application Submitted",
                "Your application has been submitted.",
                "/student/applications/1",
                "APPLICATION",
                1L
        );
    }
}
