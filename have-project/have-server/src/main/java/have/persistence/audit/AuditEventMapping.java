package have.persistence.audit;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.audit.AuditEvent;
import have.common.code.AuditAction;
import have.persistence.TableMapping;
import org.springframework.stereotype.Component;

@Component
public class AuditEventMapping implements TableMapping<AuditEvent> {

    @Override
    public Class<AuditEvent> getType() {
        return AuditEvent.class;
    }

    @Override
    public String getTableName() {
        return "audit_event";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("event_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    @Override
    public Map<String, Object> getColumns(AuditEvent event) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("event_id", event.getEventId());
        row.put("work_id", event.getWorkId());
        row.put("version_no", event.getVersionNo());
        row.put("actor_id", event.getActorId());
        row.put("action", event.getAction().name());
        row.put("reason", event.getReason());
        row.put("occurred_at", event.getOccurredAt());
        row.put("prev_hash", event.getPrevHash());
        row.put("event_hash", event.getEventHash());
        return row;
    }

    @Override
    public AuditEvent getEntity(Map<String, Object> row) {
        return new AuditEvent((Long) row.get("event_id"), (Long) row.get("work_id"),
                (Integer) row.get("version_no"), (Long) row.get("actor_id"),
                AuditAction.valueOf((String) row.get("action")), (String) row.get("reason"),
                (Instant) row.get("occurred_at"), (String) row.get("prev_hash"), (String) row.get("event_hash"));
    }

    @Override
    public AuditEvent setGeneratedKey(AuditEvent event, long key) {
        return new AuditEvent(key, event.getWorkId(), event.getVersionNo(), event.getActorId(),
                event.getAction(), event.getReason(), event.getOccurredAt(), event.getPrevHash(), event.getEventHash());
    }
}
