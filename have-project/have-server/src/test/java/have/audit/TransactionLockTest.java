package have.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

class TransactionLockTest {

    private final TransactionLock lock = new TransactionLock();

    @ParameterizedTest
    @ValueSource(ints = {TransactionSynchronization.STATUS_COMMITTED, TransactionSynchronization.STATUS_ROLLED_BACK})
    void 같은_작업은_트랜잭션_종료를_기다리고_다른_작업은_진행한다(int completionStatus) throws Exception {
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        CountDownLatch nextStarted = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(3);
        try {
            Future<?> first = executor.submit(() -> {
                TransactionSynchronizationManager.initSynchronization();
                TransactionSynchronizationManager.setActualTransactionActive(true);
                try {
                    lock.withLock(12L, () -> null);
                    lock.withLock(12L, () -> null);
                    assertEquals(1, TransactionSynchronizationManager.getSynchronizations().size());
                    locked.countDown();
                    assertTrue(finish.await(10, TimeUnit.SECONDS));
                } finally {
                    completeTransaction(completionStatus);
                }
                return null;
            });
            assertTrue(locked.await(5, TimeUnit.SECONDS));

            Future<?> next = executor.submit(() -> {
                nextStarted.countDown();
                lock.withLock(12L, () -> null);
            });
            assertTrue(nextStarted.await(5, TimeUnit.SECONDS));
            executor.submit(() -> lock.withLock(13L, () -> null)).get(5, TimeUnit.SECONDS);
            assertThrows(TimeoutException.class, () -> next.get(200, TimeUnit.MILLISECONDS));

            finish.countDown();
            first.get(5, TimeUnit.SECONDS);
            next.get(5, TimeUnit.SECONDS);
        } finally {
            finish.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void 중단된_트랜잭션의_같은_작업을_새_트랜잭션에서_기록하려면_거절한다() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            lock.withLock(12L, () -> null);
            List<TransactionSynchronization> outer = TransactionSynchronizationManager.getSynchronizations();
            TransactionSynchronizationManager.clearSynchronization();
            TransactionSynchronizationManager.initSynchronization();
            try {
                assertThrows(IllegalStateException.class, () -> lock.withLock(12L, () -> null));
            } finally {
                TransactionSynchronizationManager.clearSynchronization();
                TransactionSynchronizationManager.initSynchronization();
                outer.forEach(TransactionSynchronizationManager::registerSynchronization);
            }
        } finally {
            completeTransaction(TransactionSynchronization.STATUS_ROLLED_BACK);
        }
    }

    @Test
    void 트랜잭션_밖에서_쓰기가_실패해도_다음_요청이_잠금을_얻는다() throws Exception {
        assertThrows(IllegalStateException.class, () -> lock.withLock(12L, () -> {
            throw new IllegalStateException("저장 실패");
        }));

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            executor.submit(() -> lock.withLock(12L, () -> null)).get(5, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
    }

    private static void completeTransaction(int completionStatus) {
        try {
            TransactionSynchronizationUtils.triggerAfterCompletion(completionStatus);
        } finally {
            TransactionSynchronizationManager.clear();
        }
    }
}
