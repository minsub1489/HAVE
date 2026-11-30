package have.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import have.common.code.NotificationType;
import have.persistence.StubPersistence;
import have.persistence.audit.NotificationMapping;
import have.persistence.audit.NotificationRepository;
import org.junit.jupiter.api.Test;

class NotificationReadTest {

    @Test
    void 같은_알림에_동시_읽음_요청이_와도_첫_읽음_시각을_유지한다() throws Exception {
        Instant createdAt = Instant.parse("2026-11-27T05:14:02Z");
        Instant firstReadAt = Instant.parse("2026-11-28T05:14:02.123456Z");
        Clock clock = mock(Clock.class);
        when(clock.instant()).thenReturn(firstReadAt.plusNanos(789), firstReadAt.plusSeconds(1));
        NotificationRepository repository = new NotificationRepository(new StubPersistence(List.of(new NotificationMapping())));
        Notification notification = repository.save(new Notification(null, 2L, 21L, NotificationType.REVIEW_REQUESTED,
                createdAt, null));
        NotificationGateway gateway = new NotificationGateway(repository, clock);

        ExecutorService executor = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Notification>> reads = new ArrayList<>();
            for (int i = 0; i < 32; i++) {
                reads.add(executor.submit(() -> {
                    start.await();
                    return gateway.setRead(notification.getNotificationId(), 2L);
                }));
            }
            start.countDown();
            for (Future<Notification> read : reads) {
                assertEquals(firstReadAt, read.get(5, TimeUnit.SECONDS).getReadAt());
            }
        } finally {
            start.countDown();
            executor.shutdownNow();
        }

        assertEquals(firstReadAt, repository.getById(notification.getNotificationId()).getReadAt());
        assertEquals(createdAt, repository.getById(notification.getNotificationId()).getCreatedAt());
        verify(clock).instant();
    }
}
