package have.audit;

import java.time.Instant;

import have.common.code.NotificationType;

/** 사용자 알림함에 들어가는 항목. 읽기 전에는 readAt이 null이다. */
public final class Notification {

    private final Long notificationId;
    private final long userId;
    private final long versionId;
    private final NotificationType type;
    private final Instant createdAt;
    private final Instant readAt;

    public Notification(Long notificationId, long userId, long versionId, NotificationType type,
            Instant createdAt, Instant readAt) {
        this.notificationId = notificationId;
        this.userId = userId;
        this.versionId = versionId;
        this.type = type;
        this.createdAt = createdAt;
        this.readAt = readAt;
    }

    public Long getNotificationId() {
        return notificationId;
    }

    public long getUserId() {
        return userId;
    }

    public long getVersionId() {
        return versionId;
    }

    public NotificationType getType() {
        return type;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getReadAt() {
        return readAt;
    }
}
