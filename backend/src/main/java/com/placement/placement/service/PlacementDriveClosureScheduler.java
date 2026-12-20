package com.placement.placement.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically transitions expired OPEN placement drives to CLOSED.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(
        prefix = "app.drive",
        name = "closure-scheduler-enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class PlacementDriveClosureScheduler {

    private final PlacementDriveService driveService;

    @Scheduled(fixedDelayString = "${app.drive.closure-check-interval-ms:60000}")
    public void closeExpiredDrives() {
        try {
            int closedCount = driveService.closeExpiredOpenDrives();
            if (closedCount > 0) {
                log.info("Transitioned {} expired OPEN placement drive(s) to CLOSED", closedCount);
            }
        } catch (Exception ex) {
            log.error("Failed to execute automatic placement drive closure task", ex);
        }
    }
}
