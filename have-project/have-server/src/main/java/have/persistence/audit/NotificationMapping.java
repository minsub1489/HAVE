package have.persistence.audit;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.audit.Notification;
import have.common.code.NotificationType;
import have.persistence.TableMapping;
import org.springframework.stereotype.Component;

@Component
public class NotificationMapping implements TableMapping<Notification> {

    @Override
    public Class<Notification> getType() {
        return Notification.class;
    }

    @Override
    public String getTableName() {
        return "notification";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("notification_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    @Override
    public Map<String, Object> getColumns(Notification notification) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("notification_id", notification.getNotificationId());
        row.put("user_id", notification.getUserId());
        row.put("version_id", notification.getVersionId());
        row.put("type", notification.getType().name());
        row.put("created_at", notification.getCreatedAt());
        row.put("read_at", notification.getReadAt());
        return row;
    }

    @Override
    public Notification getEntity(Map<String, Object> row) {
        return new Notification((Long) row.get("notification_id"), (Long) row.get("user_id"),
                (Long) row.get("version_id"), NotificationType.valueOf((String) row.get("type")),
                (Instant) row.get("created_at"), (Instant) row.get("read_at"));
    }

    @Override
    public Notification setGeneratedKey(Notification notification, long key) {
        return new Notification(key, notification.getUserId(), notification.getVersionId(), notification.getType(),
                notification.getCreatedAt(), notification.getReadAt());
    }
}
