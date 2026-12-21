package com.placement.dashboard.dto;

import com.placement.dashboard.dto.AdminDashboardResponse.PlacementStatistics;
import com.placement.dashboard.dto.AdminDashboardResponse.StudentStatistics;
import lombok.Builder;
import lombok.Getter;

/**
 * Branch-scoped read-only dashboard summary for an active {@code BRANCH_ADMIN},
 * isolated strictly to their database-assigned JECRC Foundation branch.
 */
@Getter
@Builder
public class BranchAdminDashboardResponse {

    private final String assignedBranch;
    private final String assignedBranchName;
    private final StudentStatistics studentStatistics;
    private final PlacementStatistics placementStatistics;
    private final BranchDriveStatistics driveStatistics;

    @Getter
    @Builder
    public static class BranchDriveStatistics {
        private final long totalAccessibleDrives;
        private final long openDrives;
        private final long currentlyOpenDrives;
        private final long draftDrives;
        private final long closedDrives;
        private final long completedDrives;
        private final long cancelledDrives;
    }
}
