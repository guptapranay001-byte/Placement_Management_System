package com.placement.common.util;

import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Coordinates physical filesystem cleanup actions with Spring transaction lifecycle callbacks
 * so deleted/replaced files are only removed after DB commit and failed uploads clean up on rollback.
 */
@Slf4j
public final class TransactionFileCleanup {

    private TransactionFileCleanup() {
    }

    /**
     * Runs the cleanup action after the active Spring transaction commits,
     * or immediately when no transaction synchronization is active.
     */
    public static void runAfterCommit(Runnable action) {
        if (action == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    executeSafely(action, "after-commit");
                }
            });
            return;
        }
        executeSafely(action, "immediate after-commit");
    }

    /**
     * Runs the cleanup action if the active Spring transaction completes without committing
     * (rollback or unknown outcome), or immediately when no transaction synchronization is active.
     */
    public static void runOnRollback(Runnable action) {
        if (action == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        executeSafely(action, "rollback");
                    }
                }
            });
            return;
        }
        executeSafely(action, "immediate rollback");
    }

    private static void executeSafely(Runnable action, String phase) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            log.warn("Failed to execute {} file cleanup action: {}", phase, ex.getMessage(), ex);
        }
    }
}
