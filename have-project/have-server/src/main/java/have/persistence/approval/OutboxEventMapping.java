package have.persistence.approval;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.approval.OutboxEvent;
import have.common.code.DeliveryState;
import have.persistence.TableMapping;

import org.springframework.stereotype.Component;

@Component
public class OutboxEventMapping implements TableMapping<OutboxEvent> {

    @Override
    public Class<OutboxEvent> getType() {
        return OutboxEvent.class;
    }

    @Override
    public String getTableName() {
        return "outbox_event";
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
    public Map<String, Object> getColumns(OutboxEvent entity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("event_id", entity.getEventId());
        row.put("certificate_id", entity.getCertificateId());
        row.put("delivery_state", entity.getDeliveryState().name());
        row.put("retry_count", entity.getRetryCount());
        return row;
    }

    @Override
    public OutboxEvent getEntity(Map<String, Object> row) {
        return new OutboxEvent((Long) row.get("event_id"),
                (Long) row.get("certificate_id"),
                DeliveryState.valueOf((String) row.get("delivery_state")),
                (Integer) row.get("retry_count"));
    }

    @Override
    public OutboxEvent setGeneratedKey(OutboxEvent entity, long key) {
        Map<String, Object> row = getColumns(entity);
        row.put("event_id", key);
        return getEntity(row);
    }
}
