package have.audit;

import java.time.Instant;
import java.util.List;

import have.auth.TokenService;
import have.common.ApiException;
import have.common.code.NotificationType;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationGateway gateway;
    private final TokenService tokens;

    public NotificationController(NotificationGateway gateway, TokenService tokens) {
        this.gateway = gateway;
        this.tokens = tokens;
    }

    @GetMapping
    public ResponseEntity<List<NotificationResponse>> getNotifications(
            @RequestParam(name = "unread", defaultValue = "false") String unread) {
        if (!"true".equals(unread) && !"false".equals(unread)) {
            throw ApiException.badRequest("요청 형식을 확인해 주세요.");
        }
        List<NotificationResponse> body = gateway.getNotifications(getCurrentUserId(), Boolean.parseBoolean(unread))
                .stream().map(NotificationResponse::new).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    @PostMapping("/{notificationId}/read")
    public ResponseEntity<NotificationResponse> setRead(@PathVariable("notificationId") String notificationId) {
        long id;
        try {
            id = Long.parseLong(notificationId);
        } catch (NumberFormatException e) {
            throw ApiException.badRequest("요청 형식을 확인해 주세요.");
        }
        Notification response = gateway.setRead(id, getCurrentUserId());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new NotificationResponse(response));
    }

    private long getCurrentUserId() {
        Long userId = tokens.getCurrentUserId();
        if (userId == null) {
            throw ApiException.unauthorized("로그인이 필요해요.");
        }
        return userId;
    }

    static final class NotificationResponse {
        private final Notification notification;

        private NotificationResponse(Notification notification) {
            this.notification = notification;
        }

        public Long getNotificationId() {
            return notification.getNotificationId();
        }

        public NotificationType getType() {
            return notification.getType();
        }

        public long getVersionId() {
            return notification.getVersionId();
        }

        public Instant getCreatedAt() {
            return notification.getCreatedAt();
        }

        public Instant getReadAt() {
            return notification.getReadAt();
        }
    }
}
