package have.audit;

import java.util.HashSet;
import java.util.Set;

import have.common.code.AuditAction;
import have.common.code.NotificationType;
import have.common.code.WorkStatus;
import have.work.status.StatusChange;
import have.work.status.WorkStatusObserver;
import have.work.status.WorkStatusSubject;
import org.springframework.stereotype.Component;

@Component
public class NotificationObserver implements WorkStatusObserver {

    private final INotification gateway;

    public NotificationObserver(INotification gateway) {
        this.gateway = gateway;
    }

    @Override
    public void update(WorkStatusSubject subject) {
        StatusChange change = subject.getState();
        AuditAction action = StatusChangeAction.getAction(change);
        switch (action) {
            case REQUEST_REVIEW -> notify(change, NotificationType.REVIEW_REQUESTED, change.getReviewerId());
            case CANCEL_REQUEST -> notify(change, NotificationType.REQUEST_CANCELED, change.getReviewerId());
            case SUBMIT_ANSWERS -> notify(change, change.isResubmission()
                    ? NotificationType.RESUBMITTED : NotificationType.ANSWERS_SUBMITTED, change.getReviewerId());
            case REQUEST_REVISION -> notify(change, NotificationType.REVISION_REQUESTED, change.getAuthorId());
            case RESUBMIT -> {
                // 새 과제가 필요한 재제출은 이후 답변 제출에서 알린다.
                if (change.getTo() == WorkStatus.REVIEW_PENDING) {
                    notify(change, NotificationType.RESUBMITTED, change.getReviewerId());
                }
            }
            case PASS_REVIEW -> notify(change, NotificationType.REVIEW_PASSED,
                    change.getApproverId(), change.getAuthorId());
            case APPROVE -> notify(change, NotificationType.APPROVED, change.getAuthorId(), change.getReviewerId());
            case REJECT -> notify(change, NotificationType.REJECTED, change.getAuthorId(), change.getReviewerId());
            case null, default -> {
            }
        }
    }

    private void notify(StatusChange change, NotificationType type, Long... userIds) {
        Set<Long> notified = new HashSet<>();
        for (Long userId : userIds) {
            if (userId != null && notified.add(userId)) {
                gateway.notify(userId, type, change.getVersionId());
            }
        }
    }
}
