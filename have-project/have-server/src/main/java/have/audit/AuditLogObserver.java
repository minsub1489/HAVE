package have.audit;

import have.common.code.AuditAction;
import have.work.status.StatusChange;
import have.work.status.WorkStatusObserver;
import have.work.status.WorkStatusSubject;
import org.springframework.stereotype.Component;

@Component
public class AuditLogObserver implements WorkStatusObserver {

    private final IAuditLog auditLog;

    public AuditLogObserver(IAuditLog auditLog) {
        this.auditLog = auditLog;
    }

    @Override
    public void update(WorkStatusSubject subject) {
        StatusChange change = subject.getState();
        AuditAction action = StatusChangeAction.getAction(change);
        if (action == null) {
            throw new IllegalStateException("감사 행동이 정의되지 않은 작업 상태 전이입니다: "
                    + change.getFrom() + " -> " + change.getTo());
        }
        auditLog.record(change.getWorkId(), change.getActorId(), action,
                AuditPayload.of(change.getVersionNo(), change.getReason()));
    }
}
