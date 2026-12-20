package com.placement.notification.service;

import com.placement.config.NotificationProperties;
import com.placement.notification.event.EmailNotificationPayload;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

/**
 * Generates clean HTML email subjects and bodies for notifications while escaping user-controlled text.
 */
@Component
@RequiredArgsConstructor
public class NotificationEmailTemplateBuilder {

    private final NotificationProperties notificationProperties;

    public String buildSubject(EmailNotificationPayload payload) {
        return "[Placement Portal] " + payload.title();
    }

    public String buildHtmlBody(EmailNotificationPayload payload) {
        String recipientName = StringUtils.hasText(payload.recipientName())
                ? HtmlUtils.htmlEscape(payload.recipientName())
                : "User";
        String safeTitle = HtmlUtils.htmlEscape(payload.title());
        String safeMessage = HtmlUtils.htmlEscape(payload.message()).replace("\n", "<br/>");
        String safeCategory = HtmlUtils.htmlEscape(payload.notificationType().name().replace('_', ' '));
        String resolvedUrl = resolveActionUrl(payload.actionUrl());

        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html><body style=\"font-family:Arial,sans-serif;color:#1f2937;background:#f9fafb;padding:24px;\">")
                .append("<div style=\"max-width:600px;margin:0 auto;background:#ffffff;border:1px solid #e5e7eb;border-radius:8px;padding:24px;\">")
                .append("<p style=\"font-size:12px;color:#4f46e5;font-weight:bold;margin:0 0 8px 0;\">")
                .append(safeCategory)
                .append("</p>")
                .append("<h2 style=\"margin:0 0 16px 0;color:#111827;\">")
                .append(safeTitle)
                .append("</h2>")
                .append("<p style=\"margin:0 0 12px 0;\">Hello ")
                .append(recipientName)
                .append(",</p>")
                .append("<p style=\"margin:0 0 20px 0;line-height:1.6;\">")
                .append(safeMessage)
                .append("</p>");

        if (resolvedUrl != null) {
            String safeUrl = HtmlUtils.htmlEscape(resolvedUrl);
            html.append("<p style=\"margin:0 0 20px 0;\">")
                    .append("<a href=\"")
                    .append(safeUrl)
                    .append("\" style=\"display:inline-block;background:#4f46e5;color:#ffffff;text-decoration:none;padding:10px 18px;border-radius:6px;font-weight:bold;\">")
                    .append("Open in Placement Portal")
                    .append("</a></p>");
        }

        html.append("<hr style=\"border:none;border-top:1px solid #e5e7eb;margin:20px 0;\"/>")
                .append("<p style=\"font-size:12px;color:#6b7280;margin:0;\">")
                .append("This is an automated message from the College Placement Management System.")
                .append("</p></div></body></html>");
        return html.toString();
    }

    private String resolveActionUrl(String actionUrl) {
        if (!StringUtils.hasText(actionUrl)) {
            return null;
        }
        String trimmed = actionUrl.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        if (trimmed.startsWith("/") && !trimmed.startsWith("//")) {
            String baseUrl = notificationProperties.getEmail().getFrontendBaseUrl();
            if (!StringUtils.hasText(baseUrl)) {
                return null;
            }
            String cleanBase = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
            return cleanBase + trimmed;
        }
        return null;
    }
}
