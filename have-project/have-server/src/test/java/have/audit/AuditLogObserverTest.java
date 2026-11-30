package have.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import have.common.code.AuditAction;
import have.common.code.WorkStatus;
import have.work.status.StatusChange;
import have.work.status.WorkStatusSubject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

class AuditLogObserverTest {

    private final IAuditLog audit = mock(IAuditLog.class);
    private final WorkStatusSubject subject = mock(WorkStatusSubject.class);
    private final AuditLogObserver observer = new AuditLogObserver(audit);

    @ParameterizedTest
    @CsvSource(value = {
        "DRAFT, SUBMITTED, false, false, UPLOAD_VERSION",
        "NONE, SUBMITTED, true, false, UPLOAD_VERSION",
        "SUBMITTED, CHALLENGE_PENDING, false, false, REQUEST_REVIEW",
        "CHALLENGE_PENDING, REVIEW_PENDING, false, false, SUBMIT_ANSWERS",
        "CHALLENGE_PENDING, REVIEW_PENDING, false, true, SUBMIT_ANSWERS",
        "CHALLENGE_PENDING, SUBMITTED, false, false, CANCEL_REQUEST",
        "REVIEW_PENDING, SUBMITTED, false, false, CANCEL_REQUEST",
        "REVIEW_PENDING, IN_REVIEW, false, false, START_REVIEW",
        "IN_REVIEW, APPROVAL_PENDING, false, false, PASS_REVIEW",
        "IN_REVIEW, REVISION_REQUIRED, false, false, REQUEST_REVISION",
        "APPROVAL_PENDING, APPROVED, false, false, APPROVE",
        "APPROVAL_PENDING, REVISION_REQUIRED, false, false, REJECT",
        "NONE, REVIEW_PENDING, true, true, RESUBMIT",
        "NONE, CHALLENGE_PENDING, true, true, RESUBMIT"
    }, nullValues = "NONE")
    void 상태_전이를_감사_행동으로_바꾸고_버전과_사유를_전달한다(WorkStatus from, WorkStatus to,
            boolean newVersion, boolean resubmission, AuditAction action) {
        when(subject.getState()).thenReturn(new StatusChange(12L, 125L, 3, from, to, 7L,
                newVersion, null, resubmission, 2L, 3L, 4L, "상태 변경 사유"));

        observer.update(subject);

        ArgumentCaptor<AuditPayload> payload = ArgumentCaptor.forClass(AuditPayload.class);
        verify(audit).record(eq(12L), eq(7L), eq(action), payload.capture());
        assertEquals(3, payload.getValue().getVersionNo());
        assertEquals("상태 변경 사유", payload.getValue().getReason());
    }

    @Test
    void 정의되지_않은_상태_전이는_기록_없이_실패한다() {
        when(subject.getState()).thenReturn(new StatusChange(12L, 125L, 3, WorkStatus.SUBMITTED,
                WorkStatus.APPROVED, 7L, false, null, false, 2L, 3L, 4L, null));

        assertThrows(IllegalStateException.class, () -> observer.update(subject));
        verifyNoInteractions(audit);
    }
}
