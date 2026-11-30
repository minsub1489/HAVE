package have.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.auth.User;
import have.common.ApiException;
import have.common.code.AuditAction;
import have.persistence.StubPersistence;
import have.persistence.audit.AuditEventMapping;
import have.persistence.audit.HistoryRepository;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class HistoryServiceTest {

    @Test
    void 필터와_행위자와_최신_상태를_반환하고_변경된_이력을_찾는다() {
        var persistence = new StubPersistence(List.of(new AuditEventMapping()));
        var repository = new HistoryRepository(persistence);
        var audit = new AuditLogService(repository);
        User alice = new User(1, "김하늘", null, null);
        IAuthorization auth = mock(IAuthorization.class);
        when(auth.getCurrentUser()).thenReturn(alice);
        when(auth.isAuthorized(1, 10, AuthAction.VIEW)).thenReturn(true);
        when(auth.getUser(1)).thenReturn(alice);
        var history = new HistoryService(repository, auth);
        audit.record(10, 1L, AuditAction.APPROVE, AuditPayload.of(1));
        audit.record(10, null, AuditAction.VERIFY, AuditPayload.of(2));

        var events = history.getHistory(10, 1, "approval");
        assertThat(events).singleElement().satisfies(event -> {
            assertThat(event.getAction()).isEqualTo(AuditAction.APPROVE);
            assertThat(event.getActor().getName()).isEqualTo("김하늘");
        });
        assertThat(history.getLatestStatus(10).getEventCount()).isEqualTo(2);
        assertThat(history.getLatestStatus(10).getLastEvent().getActor()).isNull();
        assertThat(history.isChainValid(10).isValid()).isTrue();
        assertThatThrownBy(() -> history.getHistory(10, null, "invalid"))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> history.getLatestStatus(20))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        AuditEvent original = repository.getByWork(10).getFirst();
        persistence.save(new AuditEvent(original.getEventId(), 10, 1, 1L, AuditAction.APPROVE, "수정된 이유",
                original.getOccurredAt(), original.getPrevHash(), original.getEventHash()));
        assertThat(history.isChainValid(10).isValid()).isFalse();
        assertThat(history.isChainValid(10).getBrokenEventId()).isEqualTo(original.getEventId());
    }
}
