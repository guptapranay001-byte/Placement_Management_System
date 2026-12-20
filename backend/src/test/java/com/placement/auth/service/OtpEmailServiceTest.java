package com.placement.auth.service;

import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.common.exception.OtpDeliveryException;
import com.placement.config.OtpProperties;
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

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OtpEmailServiceTest {

    @Mock
    private ObjectProvider<JavaMailSender> mailSenderProvider;
    @Mock
    private JavaMailSender mailSender;

    private OtpProperties otpProperties;
    private OtpEmailService otpEmailService;
    private User studentUser;

    @BeforeEach
    void setUp() {
        otpProperties = new OtpProperties();
        otpProperties.setExpiryMinutes(5);
        otpProperties.setFromAddress("verify@placetrack.local");
        otpProperties.setFromName("PlaceTrack Placement Cell");

        otpEmailService = new OtpEmailService(otpProperties, mailSenderProvider);

        studentUser = new User();
        studentUser.setId(1L);
        studentUser.setFullName("Pranay <script>alert(1)</script>");
        studentUser.setEmail("pranay.it27@jecrc.ac.in");
        studentUser.setRole(UserRole.STUDENT);
        studentUser.setInstitution(Institution.JECRC_FOUNDATION);
    }

    @Test
    void sendVerificationOtp_sendsEscapedHtmlMessageWhenSmtpConfigured() throws Exception {
        ReflectionTestUtils.setField(otpEmailService, "mailHost", "smtp.gmail.com");
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        when(mailSender.createMimeMessage()).thenReturn(message);

        otpEmailService.sendVerificationOtp(studentUser, "048291");

        verify(mailSender).send(message);
        String body = (String) message.getContent();
        assertThat(body).contains("048291");
        assertThat(body).contains("JECRC Foundation");
        assertThat(body).doesNotContain("<script>");
    }

    @Test
    void sendVerificationOtp_throwsOtpDeliveryExceptionWhenHostMissingOrSendFails() {
        ReflectionTestUtils.setField(otpEmailService, "mailHost", "");

        assertThatThrownBy(() -> otpEmailService.sendVerificationOtp(studentUser, "123456"))
                .isInstanceOf(OtpDeliveryException.class);
        verifyNoInteractions(mailSender);

        ReflectionTestUtils.setField(otpEmailService, "mailHost", "smtp.gmail.com");
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        when(mailSender.createMimeMessage()).thenReturn(message);
        doThrow(new MailSendException("Connection timed out")).when(mailSender).send(message);

        assertThatThrownBy(() -> otpEmailService.sendVerificationOtp(studentUser, "123456"))
                .isInstanceOf(OtpDeliveryException.class)
                .hasMessageContaining("Resend OTP");
    }
}
