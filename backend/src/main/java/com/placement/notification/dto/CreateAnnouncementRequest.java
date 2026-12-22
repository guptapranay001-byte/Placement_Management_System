package com.placement.notification.dto;

import com.placement.auth.entity.UserRole;
import com.placement.notification.entity.NotificationType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Set;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateAnnouncementRequest {

    @NotBlank(message = "Title is required")
    @Size(max = 200, message = "Title must not exceed 200 characters")
    private String title;

    @NotBlank(message = "Message is required")
    @Size(max = 4000, message = "Message must not exceed 4000 characters")
    private String message;

    private NotificationType notificationType;

    @Size(max = 500, message = "Recipient roles must not exceed 500 entries")
    private Set<UserRole> recipientRoles;

    @Size(max = 500, message = "Recipient user IDs must not exceed 500 entries")
    private Set<Long> recipientUserIds;

    @Size(max = 20, message = "Branch must not exceed 20 characters")
    private String branch;

    @Size(max = 500, message = "Action URL must not exceed 500 characters")
    private String actionUrl;
}
