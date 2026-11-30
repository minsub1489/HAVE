package have.audit;

import have.common.code.AuditAction;
import have.common.code.WorkStatus;
import have.work.status.StatusChange;

/** 같은 상태 변경을 읽는 이력과 알림 옵서버가 전이 판정을 공유한다. */
final class StatusChangeAction {

    private StatusChangeAction() {
    }

    static AuditAction getAction(StatusChange change) {
        WorkStatus to = change.getTo();
        if (change.isNewVersion()) {
            if (change.isResubmission()) {
                return to == WorkStatus.REVIEW_PENDING || to == WorkStatus.CHALLENGE_PENDING
                        ? AuditAction.RESUBMIT : null;
            }
            return to == WorkStatus.SUBMITTED ? AuditAction.UPLOAD_VERSION : null;
        }

        return switch (change.getFrom()) {
            case DRAFT -> to == WorkStatus.SUBMITTED ? AuditAction.UPLOAD_VERSION : null;
            case SUBMITTED -> to == WorkStatus.CHALLENGE_PENDING ? AuditAction.REQUEST_REVIEW : null;
            case CHALLENGE_PENDING -> switch (to) {
                case REVIEW_PENDING -> AuditAction.SUBMIT_ANSWERS;
                case SUBMITTED -> AuditAction.CANCEL_REQUEST;
                default -> null;
            };
            case REVIEW_PENDING -> switch (to) {
                case IN_REVIEW -> AuditAction.START_REVIEW;
                case SUBMITTED -> AuditAction.CANCEL_REQUEST;
                default -> null;
            };
            case IN_REVIEW -> switch (to) {
                case APPROVAL_PENDING -> AuditAction.PASS_REVIEW;
                case REVISION_REQUIRED -> AuditAction.REQUEST_REVISION;
                default -> null;
            };
            case APPROVAL_PENDING -> switch (to) {
                case APPROVED -> AuditAction.APPROVE;
                case REVISION_REQUIRED -> AuditAction.REJECT;
                default -> null;
            };
            case REVISION_REQUIRED, APPROVED -> null;
            case null -> null;
        };
    }
}
