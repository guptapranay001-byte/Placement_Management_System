package com.placement.support;

import jakarta.mail.Address;
import jakarta.mail.BodyPart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * In-memory test double for {@link JavaMailSender} used across {@code @SpringBootTest}
 * suites on the {@code test} profile so no real SMTP connections occur during tests.
 */
@Component
@Primary
@Profile("test")
public class CapturingTestMailSender implements JavaMailSender {

    private static final Pattern OTP_IN_HTML = Pattern.compile(">\\s*(\\d{6})\\s*<");

    private final List<MimeMessage> sentMessages = new CopyOnWriteArrayList<>();
    private final Map<String, String> latestOtpByEmail = new ConcurrentHashMap<>();
    private final Set<String> failNextRecipientEmails = ConcurrentHashMap.newKeySet();

    @Override
    public MimeMessage createMimeMessage() {
        return new MimeMessage(Session.getInstance(new Properties()));
    }

    @Override
    public MimeMessage createMimeMessage(InputStream contentStream) throws MailException {
        try {
            return new MimeMessage(Session.getInstance(new Properties()), contentStream);
        } catch (Exception ex) {
            throw new MailSendException("Failed to build MimeMessage from stream", ex);
        }
    }

    @Override
    public void send(MimeMessage mimeMessage) throws MailException {
        try {
            Address[] recipients = mimeMessage.getAllRecipients();
            String recipient = recipients != null && recipients.length > 0
                    ? recipients[0].toString().trim().toLowerCase(Locale.ROOT)
                    : "";

            if (failNextRecipientEmails.remove(recipient)) {
                throw new MailSendException("Simulated SMTP delivery failure for " + recipient);
            }

            sentMessages.add(mimeMessage);
            String body = extractBodyText(mimeMessage);
            Matcher matcher = OTP_IN_HTML.matcher(body);
            if (matcher.find() && !recipient.isBlank()) {
                latestOtpByEmail.put(recipient, matcher.group(1));
            }
        } catch (MailException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new MailSendException("Failed to capture test email", ex);
        }
    }

    @Override
    public void send(MimeMessage... mimeMessages) throws MailException {
        for (MimeMessage msg : mimeMessages) {
            send(msg);
        }
    }

    @Override
    public void send(SimpleMailMessage simpleMessage) throws MailException {
        throw new UnsupportedOperationException("SimpleMailMessage is not expected for OTP mail");
    }

    @Override
    public void send(SimpleMailMessage... simpleMessages) throws MailException {
        throw new UnsupportedOperationException("SimpleMailMessage is not expected for OTP mail");
    }

    public String getLatestOtpFor(String email) {
        if (email == null) {
            return null;
        }
        return latestOtpByEmail.get(email.trim().toLowerCase(Locale.ROOT));
    }

    public void failNextFor(String email) {
        if (email != null) {
            failNextRecipientEmails.add(email.trim().toLowerCase(Locale.ROOT));
        }
    }

    public int getSentCount() {
        return sentMessages.size();
    }

    public void clear() {
        sentMessages.clear();
        latestOtpByEmail.clear();
        failNextRecipientEmails.clear();
    }

    private String extractBodyText(MimeMessage message) throws Exception {
        Object content = message.getContent();
        if (content instanceof String text) {
            return text;
        }
        if (content instanceof MimeMultipart multipart) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < multipart.getCount(); i++) {
                BodyPart part = multipart.getBodyPart(i);
                if (part.getContent() instanceof String partText) {
                    sb.append(partText);
                }
            }
            return sb.toString();
        }
        return String.valueOf(content);
    }
}
