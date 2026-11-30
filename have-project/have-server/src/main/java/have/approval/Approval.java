package have.approval;

import java.time.Instant;

public final class Approval {

    private final Long approvalId;
    private final long caseId;
    private final long approverId;
    private final Instant approvedAt;

    public Approval(Long approvalId, long caseId, long approverId, Instant approvedAt) {
        this.approvalId = approvalId;
        this.caseId = caseId;
        this.approverId = approverId;
        this.approvedAt = approvedAt;
    }

    public Long getApprovalId() {
        return approvalId;
    }

    public long getCaseId() {
        return caseId;
    }

    public long getApproverId() {
        return approverId;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }
}
