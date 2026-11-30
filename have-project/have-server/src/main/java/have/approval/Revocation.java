package have.approval;

import java.time.Instant;

public final class Revocation {

    private final Long revocationId;
    private final long approvalId;
    private final long actorId;
    private final String reason;
    private final Instant revokedAt;
    private final String requestKey;

    public Revocation(Long revocationId, long approvalId, long actorId,
            String reason, Instant revokedAt, String requestKey) {
        this.revocationId = revocationId;
        this.approvalId = approvalId;
        this.actorId = actorId;
        this.reason = reason;
        this.revokedAt = revokedAt;
        this.requestKey = requestKey;
    }

    public Long getRevocationId() {
        return revocationId;
    }

    public long getApprovalId() {
        return approvalId;
    }

    public long getActorId() {
        return actorId;
    }

    public String getReason() {
        return reason;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public String getRequestKey() {
        return requestKey;
    }
}
