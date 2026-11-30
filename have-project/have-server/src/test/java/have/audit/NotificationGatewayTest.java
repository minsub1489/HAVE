package have.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import javax.sql.DataSource;

import have.common.code.NotificationType;
import have.common.code.WorkStatus;
import have.persistence.StubPersistence;
import have.persistence.audit.NotificationMapping;
import have.persistence.audit.NotificationRepository;
import have.work.status.StatusChange;
import have.work.status.WorkStatusSubject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(OutputCaptureExtension.class)
class NotificationGatewayTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00.123456789Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final String DELIVERY_LOG = "알림 발송 기록:";

    private final NotificationRepository repository = new NotificationRepository(
            new StubPersistence(List.of(new NotificationMapping())));
    private final NotificationGateway gateway = new NotificationGateway(repository, CLOCK);
    private final Connection connection = mock(Connection.class);
    private TransactionTemplate transaction;

    @BeforeEach
    void setUp() throws SQLException {
        DataSource dataSource = mock(DataSource.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getAutoCommit()).thenReturn(true);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @Test
    void 반려_알림은_작성자와_검토자에게_저장하고_커밋_이후에_로그를_남긴다(CapturedOutput output) throws SQLException {
        WorkStatusSubject subject = mock(WorkStatusSubject.class);
        when(subject.getState()).thenReturn(new StatusChange(12L, 125L, 3, WorkStatus.APPROVAL_PENDING,
                WorkStatus.REVISION_REQUIRED, 4L, false, null, false, 2L, 3L, 4L, "반려 사유"));
        doAnswer(invocation -> {
            assertFalse(output.getAll().contains(DELIVERY_LOG));
            return null;
        }).when(connection).commit();

        transaction.executeWithoutResult(status -> {
            new NotificationObserver(gateway).update(subject);
            assertNotification(repository.getById(1L), 2L, NotificationType.REJECTED);
            assertNotification(repository.getById(2L), 3L, NotificationType.REJECTED);
            assertNull(repository.getById(3L));
            assertFalse(output.getAll().contains(DELIVERY_LOG));
        });

        verify(connection).commit();
        assertTrue(output.getAll().contains("notificationId=1, userId=2, type=REJECTED, versionId=125"));
        assertTrue(output.getAll().contains("notificationId=2, userId=3, type=REJECTED, versionId=125"));
    }

    @Test
    void 롤백된_직접_알림의_발송_로그는_없다(CapturedOutput output) throws SQLException {
        transaction.executeWithoutResult(status -> {
            gateway.notify(2L, NotificationType.APPROVAL_REVOKED, 125L);
            status.setRollbackOnly();
        });

        verify(connection).rollback();
        verify(connection, never()).commit();
        assertFalse(output.getAll().contains(DELIVERY_LOG));
    }

    @Test
    void 커밋이_실패하면_발송_로그를_남기지_않는다(CapturedOutput output) throws SQLException {
        doThrow(new SQLException("커밋 실패")).when(connection).commit();

        assertThrows(TransactionException.class, () -> transaction.executeWithoutResult(status ->
                gateway.notify(2L, NotificationType.CERTIFICATE_ISSUED, 125L)));

        assertFalse(output.getAll().contains(DELIVERY_LOG));
    }

    @Test
    void 저장_실패는_호출자에게_전달하고_발송_로그를_남기지_않는다(CapturedOutput output) throws SQLException {
        NotificationRepository failingRepository = mock(NotificationRepository.class);
        when(failingRepository.save(any(Notification.class))).thenThrow(new IllegalStateException("저장 실패"));
        NotificationGateway failingGateway = new NotificationGateway(failingRepository, CLOCK);

        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status ->
                failingGateway.notify(2L, NotificationType.CERTIFICATE_ISSUED, 125L)));

        verify(connection).rollback();
        assertFalse(output.getAll().contains(DELIVERY_LOG));
    }

    @Test
    void 트랜잭션_없는_stub에서는_직접_알림을_저장한_뒤_로그를_남긴다(CapturedOutput output) {
        gateway.notify(2L, NotificationType.CERTIFICATE_ISSUED, 125L);

        assertNotification(repository.getById(1L), 2L, NotificationType.CERTIFICATE_ISSUED);
        assertTrue(output.getAll().contains("notificationId=1, userId=2, type=CERTIFICATE_ISSUED, versionId=125"));
    }

    private static void assertNotification(Notification notification, long userId, NotificationType type) {
        assertEquals(userId, notification.getUserId());
        assertEquals(125L, notification.getVersionId());
        assertEquals(type, notification.getType());
        assertEquals(Instant.parse("2026-11-28T10:00:00.123456Z"), notification.getCreatedAt());
        assertNull(notification.getReadAt());
    }
}
