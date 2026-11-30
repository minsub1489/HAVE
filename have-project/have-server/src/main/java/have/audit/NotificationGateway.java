package have.audit;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

import have.common.ApiException;
import have.common.code.NotificationType;
import have.persistence.audit.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class NotificationGateway implements INotification {

    private static final Logger log = LoggerFactory.getLogger(NotificationGateway.class);

    private final NotificationRepository notifications;
    private final Clock clock;
    private final TransactionLock readLock = new TransactionLock();

    @Autowired
    public NotificationGateway(NotificationRepository notifications) {
        this(notifications, Clock.systemUTC());
    }

    NotificationGateway(NotificationRepository notifications, Clock clock) {
        this.notifications = notifications;
        this.clock = clock;
    }

    @Override
    public void notify(long userId, NotificationType type, long targetId) {
        if (userId <= 0 || targetId <= 0) {
            throw new IllegalArgumentException("알림의 수신자 ID와 버전 ID는 양수여야 합니다.");
        }
        Objects.requireNonNull(type, "알림 유형이 필요합니다.");

        boolean transactional = TransactionSynchronizationManager.isActualTransactionActive();
        if (transactional && !TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("알림 발송 기록에는 트랜잭션 동기화가 필요합니다.");
        }

        Notification saved = notifications.save(new Notification(null, userId, targetId, type,
                clock.instant().truncatedTo(ChronoUnit.MICROS), null));
        if (transactional) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    logDelivery(saved);
                }
            });
        } else {
            // 트랜잭션이 없는 stub에서는 저장 호출이 성공하면 행이 즉시 보인다.
            logDelivery(saved);
        }
    }

    public List<Notification> getNotifications(long userId, boolean unreadOnly) {
        return notifications.getByUser(userId, unreadOnly);
    }

    @Transactional
    public Notification setRead(long notificationId, long userId) {
        return readLock.withLock(notificationId, () -> {
            Notification notification = notifications.getByIdAndUser(notificationId, userId);
            if (notification == null) {
                throw ApiException.notFound("알림을 찾을 수 없어요.");
            }
            if (notification.getReadAt() != null) {
                return notification;
            }
            return notifications.save(new Notification(notification.getNotificationId(), notification.getUserId(),
                    notification.getVersionId(), notification.getType(), notification.getCreatedAt(),
                    clock.instant().truncatedTo(ChronoUnit.MICROS)));
        });
    }

    private static void logDelivery(Notification notification) {
        log.info("알림 발송 기록: notificationId={}, userId={}, type={}, versionId={}",
                notification.getNotificationId(), notification.getUserId(), notification.getType(),
                notification.getVersionId());
    }
}
