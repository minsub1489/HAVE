package have.persistence.audit;

import static have.persistence.RepositoryStorageContract.assertInsertRoundTrip;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.audit.AuditEvent;
import have.audit.Notification;
import have.common.HashTool;
import have.common.code.AuditAction;
import have.common.code.NotificationType;
import have.persistence.StubPersistence;
import org.junit.jupiter.api.Test;

class AuditPersistenceTest {

    private static final Instant AT = Instant.parse("2026-11-28T10:00:00Z");
    private static final String FIRST_HASH = "a".repeat(64);
    private static final String NEXT_HASH = "b".repeat(64);

    private final AuditEventMapping auditMapping = new AuditEventMapping();
    private final NotificationMapping notificationMapping = new NotificationMapping();
    private final StubPersistence store = new StubPersistence(List.of(auditMapping, notificationMapping));
    private final HistoryRepository history = new HistoryRepository(store);

    @Test
    void 감사와_알림_대응이_stub에서_공통_저장_계약을_따른다() {
        assertInsertRoundTrip(store, auditMapping,
                new AuditEvent(null, 12L, 1, null, AuditAction.VERIFY, null, AT, HashTool.ZERO_HASH, FIRST_HASH));
        assertInsertRoundTrip(store, notificationMapping,
                new Notification(null, 2L, 21L, NotificationType.REVIEW_REQUESTED, AT, null));
    }

    @Test
    void 감사_이벤트는_자동_번호와_스키마의_열_값을_보존한다() {
        AuditEvent event = new AuditEvent(null, 12L, null, 1L, AuditAction.CREATE_WORK, null,
                AT, HashTool.ZERO_HASH, FIRST_HASH);
        AuditEvent saved = history.save(event);

        assertNull(event.getEventId());
        assertEquals(1L, saved.getEventId());

        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put("event_id", 1L);
        expected.put("work_id", 12L);
        expected.put("version_no", null);
        expected.put("actor_id", 1L);
        expected.put("action", "CREATE_WORK");
        expected.put("reason", null);
        expected.put("occurred_at", AT);
        expected.put("prev_hash", HashTool.ZERO_HASH);
        expected.put("event_hash", FIRST_HASH);
        assertEquals(expected, auditMapping.getColumns(history.getById(saved.getEventId())));
    }

    @Test
    void 감사_이력은_작업별로_이벤트_순서에_따라_읽고_기존_행은_덮어쓰지_않는다() {
        AuditEvent first = history.save(new AuditEvent(null, 12L, null, 1L, AuditAction.CREATE_WORK,
                null, AT, HashTool.ZERO_HASH, FIRST_HASH));
        history.save(new AuditEvent(null, 13L, null, 1L, AuditAction.CREATE_WORK,
                null, AT, HashTool.ZERO_HASH, FIRST_HASH));
        AuditEvent next = history.save(new AuditEvent(null, 12L, 1, null, AuditAction.VERIFY,
                null, AT.minusSeconds(1), FIRST_HASH, NEXT_HASH));

        AuditEvent replacement = new AuditEvent(first.getEventId(), 12L, null, 1L,
                AuditAction.CREATE_WORK, "덮어쓰기", AT, HashTool.ZERO_HASH, NEXT_HASH);
        assertThrows(IllegalArgumentException.class, () -> history.save(replacement));

        List<AuditEvent> events = history.getByWork(12L);
        assertEquals(List.of(first.getEventId(), next.getEventId()),
                events.stream().map(AuditEvent::getEventId).toList());
        assertNull(events.getFirst().getReason());
        assertNull(events.getLast().getActorId());
        assertEquals(1, events.getLast().getVersionNo());
        assertEquals(events.getFirst().getEventHash(), events.getLast().getPrevHash());
        assertTrue(history.getByWork(99L).isEmpty());
    }

    @Test
    void 알림은_미확인과_읽음_시각을_저장한다() {
        Notification notification = new Notification(null, 2L, 21L, NotificationType.REVIEW_REQUESTED,
                AT, null);
        Notification saved = store.save(notification);
        assertNull(notification.getNotificationId());
        assertEquals(1L, saved.getNotificationId());
        assertNull(store.getById(Notification.class, saved.getNotificationId()).getReadAt());

        Instant readAt = AT.plusSeconds(1);
        store.save(new Notification(saved.getNotificationId(), 2L, 21L,
                NotificationType.REVIEW_REQUESTED, AT, readAt));

        Notification read = store.getById(Notification.class, saved.getNotificationId());
        assertEquals(Map.of("notification_id", 1L, "user_id", 2L, "version_id", 21L,
                "type", "REVIEW_REQUESTED", "created_at", AT, "read_at", readAt),
                notificationMapping.getColumns(read));
        assertEquals(1, store.getByCondition(Notification.class, Map.of("user_id", 2L)).size());
    }
}
