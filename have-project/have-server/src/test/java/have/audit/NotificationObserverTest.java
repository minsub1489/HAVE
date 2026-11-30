package have.audit;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import have.common.code.NotificationType;
import have.common.code.WorkStatus;
import have.work.status.StatusChange;
import have.work.status.WorkStatusSubject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class NotificationObserverTest {

    private static final long VERSION_ID = 125L;
    private final INotification gateway = mock(INotification.class);
    private final WorkStatusSubject subject = mock(WorkStatusSubject.class);
    private final NotificationObserver observer = new NotificationObserver(gateway);

    @ParameterizedTest
    @CsvSource(value = {
        "SUBMITTED, CHALLENGE_PENDING, false, false, REVIEW_REQUESTED, 3, NONE",
        "CHALLENGE_PENDING, SUBMITTED, false, false, REQUEST_CANCELED, 3, NONE",
        "REVIEW_PENDING, SUBMITTED, false, false, REQUEST_CANCELED, 3, NONE",
        "CHALLENGE_PENDING, REVIEW_PENDING, false, false, ANSWERS_SUBMITTED, 3, NONE",
        "CHALLENGE_PENDING, REVIEW_PENDING, false, true, RESUBMITTED, 3, NONE",
        "IN_REVIEW, REVISION_REQUIRED, false, false, REVISION_REQUESTED, 2, NONE",
        "NONE, REVIEW_PENDING, true, true, RESUBMITTED, 3, NONE",
        "IN_REVIEW, APPROVAL_PENDING, false, false, REVIEW_PASSED, 4, 2",
        "APPROVAL_PENDING, APPROVED, false, false, APPROVED, 2, 3",
        "APPROVAL_PENDING, REVISION_REQUIRED, false, false, REJECTED, 2, 3",
        "DRAFT, SUBMITTED, false, false, NONE, NONE, NONE",
        "NONE, SUBMITTED, true, false, NONE, NONE, NONE",
        "REVIEW_PENDING, IN_REVIEW, false, false, NONE, NONE, NONE",
        "NONE, CHALLENGE_PENDING, true, true, NONE, NONE, NONE"
    }, nullValues = "NONE")
    void 상태_전이마다_지정된_수신자와_유형만_전달한다(WorkStatus from, WorkStatus to, boolean newVersion,
            boolean resubmission, NotificationType type, Long firstRecipient, Long secondRecipient) {
        when(subject.getState()).thenReturn(new StatusChange(12L, VERSION_ID, 3, from, to, 7L,
                newVersion, null, resubmission, 2L, 3L, 4L, null));

        observer.update(subject);

        if (firstRecipient != null) {
            verify(gateway).notify(firstRecipient, type, VERSION_ID);
        }
        if (secondRecipient != null) {
            verify(gateway).notify(secondRecipient, type, VERSION_ID);
        }
        verifyNoMoreInteractions(gateway);
    }

    @Test
    void 비어_있는_역할을_건너뛰고_같은_수신자에게_한_번만_알린다() {
        when(subject.getState()).thenReturn(new StatusChange(12L, VERSION_ID, 3, WorkStatus.IN_REVIEW,
                WorkStatus.APPROVAL_PENDING, 7L, false, null, false, 2L, 3L, null, null));
        observer.update(subject);

        when(subject.getState()).thenReturn(new StatusChange(12L, VERSION_ID, 3, WorkStatus.APPROVAL_PENDING,
                WorkStatus.APPROVED, 7L, false, null, false, 2L, 2L, 4L, null));
        observer.update(subject);

        verify(gateway).notify(2L, NotificationType.REVIEW_PASSED, VERSION_ID);
        verify(gateway).notify(2L, NotificationType.APPROVED, VERSION_ID);
        verifyNoMoreInteractions(gateway);
    }
}
