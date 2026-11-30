package have.persistence.audit;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import have.audit.Notification;
import have.persistence.IPersistence;
import have.persistence.Repository;

@org.springframework.stereotype.Repository
public class NotificationRepository extends Repository<Notification> {

    private static final Comparator<Notification> NEWEST_FIRST = Comparator.comparing(Notification::getCreatedAt)
            .thenComparing(Notification::getNotificationId).reversed();

    public NotificationRepository(IPersistence persistence) {
        super(persistence, Notification.class);
    }

    public List<Notification> getByUser(long userId, boolean unreadOnly) {
        return getByCondition(Map.of("user_id", userId)).stream()
                .filter(notification -> !unreadOnly || notification.getReadAt() == null)
                .sorted(NEWEST_FIRST)
                .toList();
    }

    public Notification getByIdAndUser(long notificationId, long userId) {
        return getByCondition(Map.of("notification_id", notificationId, "user_id", userId))
                .stream().findFirst().orElse(null);
    }
}
