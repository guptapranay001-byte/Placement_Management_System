package com.placement.auth.service;

import com.placement.auth.entity.Institution;
import com.placement.auth.entity.User;
import com.placement.common.exception.OtpDeliveryException;
import com.placement.config.OtpProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

/**
 * Dedicated SMTP dispatcher for student registration verification OTP emails.
 * Never logs OTP values and surfaces delivery failures via {@link OtpDeliveryException}.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OtpEmailService {

    private final OtpProperties otpProperties;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${spring.mail.host:}")
    private String mailHost;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    public void sendVerificationOtp(User studentUser, String otpCode) {
        if (!StringUtils.hasText(mailHost)) {
            throw new OtpDeliveryException(
                    "Verification email service is not configured. Please try resending the OTP once SMTP is enabled."
            );
        }

        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            throw new OtpDeliveryException(
                    "Verification email sender is currently unavailable. Please try resending the OTP."
            );
        }

        String fromAddress = resolveFromAddress();
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());

            if (StringUtils.hasText(otpProperties.getFromName())) {
                helper.setFrom(new InternetAddress(fromAddress, otpProperties.getFromName(), StandardCharsets.UTF_8.name()));
            } else {
                helper.setFrom(fromAddress);
            }

            helper.setTo(studentUser.getEmail());
            helper.setSubject("PlaceTrack Email Verification Code");
            helper.setText(buildHtmlBody(studentUser, otpCode), true);

            mailSender.send(message);
        } catch (MailException | MessagingException | UnsupportedEncodingException ex) {
            log.warn("Failed to deliver verification OTP email to {}: {}", studentUser.getEmail(), ex.getMessage());
            throw new OtpDeliveryException(
                    "Your account is pending verification, but the verification OTP email could not be sent right now. Please try Resend OTP.",
                    ex
            );
        }
    }

    private String resolveFromAddress() {
        if (StringUtils.hasText(otpProperties.getFromAddress())) {
            return otpProperties.getFromAddress().trim();
        }
        if (StringUtils.hasText(mailUsername)) {
            return mailUsername.trim();
        }
        throw new OtpDeliveryException("Sender email address is not configured for OTP delivery.");
    }

    private String buildHtmlBody(User studentUser, String otpCode) {
        String safeName = StringUtils.hasText(studentUser.getFullName())
                ? HtmlUtils.htmlEscape(studentUser.getFullName())
                : "Student";
        Institution institution = studentUser.getInstitution();
        String institutionLine = institution != null
                ? "Verified Institution: <strong>" + HtmlUtils.htmlEscape(institution.getDisplayName()) + "</strong>"
                : "College Placement Cell";
        String safeOtp = HtmlUtils.htmlEscape(otpCode);
        int expiryMinutes = otpProperties.getExpiryMinutes();

        return "<!DOCTYPE html><html><body style=\"font-family:Arial,sans-serif;color:#1e293b;background:#f8fafc;padding:24px;\">"
                + "<div style=\"max-width:560px;margin:0 auto;background:#ffffff;border:1px solid #e2e8f0;border-radius:10px;padding:28px;\">"
                + "<p style=\"font-size:12px;font-weight:bold;color:#1d4ed8;text-transform:uppercase;letter-spacing:0.06em;margin:0 0 8px 0;\">PlaceTrack Student Verification</p>"
                + "<h2 style=\"margin:0 0 14px 0;color:#0f172a;\">Verify Your Institutional Email</h2>"
                + "<p style=\"margin:0 0 12px 0;line-height:1.6;\">Hello " + safeName + ",</p>"
                + "<p style=\"margin:0 0 16px 0;line-height:1.6;\">Use the one-time verification code below to activate your PlaceTrack student account. "
                + institutionLine + ".</p>"
                + "<div style=\"margin:20px 0;padding:16px;text-align:center;background:#eff6ff;border:1px solid #bfdbfe;border-radius:8px;\">"
                + "<span style=\"font-family:monospace;font-size:30px;font-weight:bold;letter-spacing:0.3em;color:#1e3a8a;\">"
                + safeOtp
                + "</span></div>"
                + "<p style=\"margin:0 0 10px 0;font-size:13px;color:#475569;\">This verification code expires in <strong>"
                + expiryMinutes
                + " minutes</strong>. Never share this code with anyone.</p>"
                + "<p style=\"margin:0;font-size:12px;color:#64748b;\">If you did not create a student account, you can safely ignore this email.</p>"
                + "</div></body></html>";
    }
}
