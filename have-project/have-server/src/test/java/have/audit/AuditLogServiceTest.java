package have.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import have.common.HashTool;
import have.common.code.AuditAction;
import have.persistence.StubPersistence;
import have.persistence.audit.AuditEventMapping;
import have.persistence.audit.HistoryRepository;
import org.junit.jupiter.api.Test;

class AuditLogServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00.123456789Z");
    private final HistoryRepository history = new HistoryRepository(new StubPersistence(List.of(new AuditEventMapping())));
    private final AuditLogService audit = new AuditLogService(history, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void 첫_이벤트는_고정된_키와_null_값_및_DB_정밀도의_시각으로_해시를_계산한다() {
        audit.record(12L, null, AuditAction.VERIFY, AuditPayload.of(2));
        AuditEvent event = history.getByWork(12L).getFirst();

        String canonical = "{\"action\":\"VERIFY\",\"actorId\":null,"
                + "\"occurredAt\":\"2026-11-28T10:00:00.123456Z\",\"reason\":null,\"versionNo\":2,\"workId\":12}";
        assertEquals(HashTool.ZERO_HASH, event.getPrevHash());
        assertEquals(Instant.parse("2026-11-28T10:00:00.123456Z"), event.getOccurredAt());
        assertNull(event.getActorId());
        assertEquals(HashTool.getTextSha256(HashTool.ZERO_HASH + canonical), event.getEventHash());
    }

    @Test
    void 사유와_이전_해시가_다음_이벤트_계산에_포함된다() {
        audit.record(12L, 5L, AuditAction.CREATE_WORK, AuditPayload.none());
        audit.record(12L, 5L, AuditAction.CANCEL_REQUEST, AuditPayload.of(1, "재검토 \"필요\""));
        List<AuditEvent> events = history.getByWork(12L);

        AuditEvent first = events.getFirst();
        AuditEvent next = events.getLast();
        String canonical = "{\"action\":\"CANCEL_REQUEST\",\"actorId\":5,"
                + "\"occurredAt\":\"2026-11-28T10:00:00.123456Z\",\"reason\":\"재검토 \\\"필요\\\"\","
                + "\"versionNo\":1,\"workId\":12}";
        assertNull(first.getVersionNo());
        assertEquals(first.getEventHash(), next.getPrevHash());
        assertEquals(HashTool.getTextSha256(first.getEventHash() + canonical), next.getEventHash());

        assertThrows(IllegalArgumentException.class,
                () -> audit.record(12L, 5L, AuditAction.CANCEL_REQUEST, AuditPayload.of(0)));
        assertEquals(2, history.getByWork(12L).size());
    }

    @Test
    void 동시_요청은_작업별로_하나의_해시_체인을_만든다() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            for (int batch = 0; batch < 3; batch++) {
                CountDownLatch start = new CountDownLatch(1);
                List<Future<?>> writes = new ArrayList<>();
                for (int i = 0; i < 32; i++) {
                    long workId = 12L + i % 2;
                    writes.add(executor.submit(() -> {
                        start.await();
                        audit.record(workId, 5L, AuditAction.ADD_CONTRIBUTION, AuditPayload.of(1));
                        return null;
                    }));
                }
                start.countDown();
                for (Future<?> write : writes) {
                    write.get(5, TimeUnit.SECONDS);
                }
            }
        } finally {
            executor.shutdownNow();
        }

        for (long workId : List.of(12L, 13L)) {
            List<AuditEvent> events = history.getByWork(workId);
            assertEquals(48, events.size());
            String prevHash = HashTool.ZERO_HASH;
            for (AuditEvent event : events) {
                assertEquals(prevHash, event.getPrevHash());
                prevHash = AuditEventHash.getHash(prevHash, event.getWorkId(), event.getVersionNo(), event.getActorId(),
                        event.getAction(), event.getReason(), event.getOccurredAt());
                assertEquals(prevHash, event.getEventHash());
            }
        }
    }
}
