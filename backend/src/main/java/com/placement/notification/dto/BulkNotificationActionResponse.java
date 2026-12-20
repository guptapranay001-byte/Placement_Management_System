package com.placement.notification.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class BulkNotificationActionResponse {

    private final long affectedCount;
}
