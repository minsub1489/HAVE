package have.audit;

import java.time.Instant;

import have.common.code.AuditAction;

/** 작업에 속한 감사 이벤트. 버전 번호, 행위자, 사유는 없을 수 있다. */
public final class AuditEvent {

    private final Long eventId;
    private final long workId;
    private final Integer versionNo;
    private final Long actorId;
    private final AuditAction action;
    private final String reason;
    private final Instant occurredAt;
    private final String prevHash;
    private final String eventHash;

    public AuditEvent(Long eventId, long workId, Integer versionNo, Long actorId, AuditAction action,
            String reason, Instant occurredAt, String prevHash, String eventHash) {
        this.eventId = eventId;
        this.workId = workId;
        this.versionNo = versionNo;
        this.actorId = actorId;
        this.action = action;
        this.reason = reason;
        this.occurredAt = occurredAt;
        this.prevHash = prevHash;
        this.eventHash = eventHash;
    }

    public Long getEventId() {
        return eventId;
    }

    public long getWorkId() {
        return workId;
    }

    public Integer getVersionNo() {
        return versionNo;
    }

    public Long getActorId() {
        return actorId;
    }

    public AuditAction getAction() {
        return action;
    }

    public String getReason() {
        return reason;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getPrevHash() {
        return prevHash;
    }

    public String getEventHash() {
        return eventHash;
    }
}
