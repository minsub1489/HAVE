package have.audit;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 한 서버에서 같은 키의 변경을 직렬화하고, 트랜잭션이 있으면 종료까지 잠금을 유지한다. */
final class TransactionLock {

    private final ConcurrentMap<Long, Entry> entries = new ConcurrentHashMap<>();

    <T> T withLock(long key, Supplier<T> operation) {
        Entry entry = entries.compute(key, (id, current) -> {
            Entry selected = current == null ? new Entry() : current;
            selected.references++;
            return selected;
        });
        entry.lock.lock();

        boolean releaseOnCompletion = false;
        try {
            if (entry.completion != null) {
                if (!TransactionSynchronizationManager.isSynchronizationActive()
                        || !TransactionSynchronizationManager.getSynchronizations().contains(entry.completion)) {
                    throw new IllegalStateException("같은 키의 변경은 잠금을 가진 트랜잭션에서 수행해야 합니다.");
                }
            } else if (TransactionSynchronizationManager.isActualTransactionActive()) {
                // 다음 요청은 앞선 트랜잭션의 커밋 또는 롤백 뒤에 행을 읽어야 한다.
                TransactionSynchronization completion = new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        entry.completion = null;
                        release(key, entry);
                    }
                };
                TransactionSynchronizationManager.registerSynchronization(completion);
                entry.completion = completion;
                releaseOnCompletion = true;
            }
            return operation.get();
        } finally {
            if (!releaseOnCompletion) {
                release(key, entry);
            }
        }
    }

    private void release(long key, Entry entry) {
        entry.lock.unlock();
        entries.compute(key, (id, current) -> --current.references == 0 ? null : current);
    }

    private static final class Entry {
        private final ReentrantLock lock = new ReentrantLock();
        // 잠금 보유자와 대기자를 모두 센다. 접근은 entries.compute 안에서만 한다.
        private int references;
        private TransactionSynchronization completion;
    }
}
