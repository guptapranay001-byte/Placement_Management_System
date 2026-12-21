package com.placement.common.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class TransactionFileCleanupTest {

    @BeforeEach
    @AfterEach
    void resetSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void runAfterCommit_executesOnlyAfterSuccessfulCommit() {
        TransactionSynchronizationManager.initSynchronization();
        AtomicInteger executions = new AtomicInteger(0);

        TransactionFileCleanup.runAfterCommit(executions::incrementAndGet);
        assertThat(executions.get()).isZero();

        triggerCommit();
        assertThat(executions.get()).isEqualTo(1);
    }

    @Test
    void runAfterCommit_doesNotExecuteAfterRollback() {
        TransactionSynchronizationManager.initSynchronization();
        AtomicBoolean executed = new AtomicBoolean(false);

        TransactionFileCleanup.runAfterCommit(() -> executed.set(true));
        triggerCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);

        assertThat(executed.get()).isFalse();
    }

    @Test
    void runOnRollback_executesAfterRollbackAndUnknownCompletion() {
        TransactionSynchronizationManager.initSynchronization();
        AtomicInteger executions = new AtomicInteger(0);

        TransactionFileCleanup.runOnRollback(executions::incrementAndGet);
        assertThat(executions.get()).isZero();

        triggerCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        assertThat(executions.get()).isEqualTo(1);

        TransactionSynchronizationManager.clearSynchronization();
        TransactionSynchronizationManager.initSynchronization();

        TransactionFileCleanup.runOnRollback(executions::incrementAndGet);
        triggerCompletion(TransactionSynchronization.STATUS_UNKNOWN);
        assertThat(executions.get()).isEqualTo(2);
    }

    @Test
    void runOnRollback_doesNotExecuteAfterSuccessfulCommit() {
        TransactionSynchronizationManager.initSynchronization();
        AtomicBoolean executed = new AtomicBoolean(false);

        TransactionFileCleanup.runOnRollback(() -> executed.set(true));
        triggerCommit();

        assertThat(executed.get()).isFalse();
    }

    @Test
    void inactiveSynchronization_executesActionsImmediately() {
        assertThat(TransactionSynchronizationManager.isSynchronizationActive()).isFalse();
        AtomicInteger afterCommitCount = new AtomicInteger(0);
        AtomicInteger rollbackCount = new AtomicInteger(0);

        TransactionFileCleanup.runAfterCommit(afterCommitCount::incrementAndGet);
        TransactionFileCleanup.runOnRollback(rollbackCount::incrementAndGet);

        assertThat(afterCommitCount.get()).isEqualTo(1);
        assertThat(rollbackCount.get()).isEqualTo(1);
    }

    @Test
    void cleanupExceptions_areHandledSafelyWithoutPropagatingOrBlockingSubsequentCallbacks() {
        assertThatCode(() -> TransactionFileCleanup.runAfterCommit(null)).doesNotThrowAnyException();
        assertThatCode(() -> TransactionFileCleanup.runOnRollback(null)).doesNotThrowAnyException();

        // Inactive synchronization exception handling
        assertThatCode(() -> TransactionFileCleanup.runAfterCommit(() -> {
            throw new IllegalStateException("Disk delete failed");
        })).doesNotThrowAnyException();
        assertThatCode(() -> TransactionFileCleanup.runOnRollback(() -> {
            throw new IllegalStateException("Temp delete failed");
        })).doesNotThrowAnyException();

        // Active synchronization afterCommit exception handling
        TransactionSynchronizationManager.initSynchronization();
        AtomicBoolean secondRan = new AtomicBoolean(false);
        TransactionFileCleanup.runAfterCommit(() -> {
            throw new IllegalStateException("First afterCommit failed");
        });
        TransactionFileCleanup.runAfterCommit(() -> secondRan.set(true));
        assertThatCode(this::triggerCommit).doesNotThrowAnyException();
        assertThat(secondRan.get()).isTrue();

        TransactionSynchronizationManager.clearSynchronization();

        // Active synchronization rollback exception handling
        TransactionSynchronizationManager.initSynchronization();
        AtomicBoolean secondRollbackRan = new AtomicBoolean(false);
        TransactionFileCleanup.runOnRollback(() -> {
            throw new IllegalStateException("First rollback cleanup failed");
        });
        TransactionFileCleanup.runOnRollback(() -> secondRollbackRan.set(true));
        assertThatCode(() -> triggerCompletion(TransactionSynchronization.STATUS_ROLLED_BACK))
                .doesNotThrowAnyException();
        assertThat(secondRollbackRan.get()).isTrue();
    }

    private void triggerCommit() {
        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCommit();
        }
        triggerCompletion(TransactionSynchronization.STATUS_COMMITTED);
    }

    private void triggerCompletion(int status) {
        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCompletion(status);
        }
    }
}
