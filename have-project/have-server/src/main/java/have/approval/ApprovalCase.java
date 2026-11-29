package have.approval;

import java.time.Instant;

import have.common.code.DecisionState;

public final class ApprovalCase {

    private final Long caseId;
    private final long reviewId;
    private final long versionId;
    private final DecisionState state;
    private final String rejectionReason;
    private final Instant decidedAt;
    private final String decisionKey;

    public ApprovalCase(Long caseId, long reviewId, long versionId,
            DecisionState state, String rejectionReason, Instant decidedAt, String decisionKey) {
        this.caseId = caseId;
        this.reviewId = reviewId;
        this.versionId = versionId;
        this.state = state;
        this.rejectionReason = rejectionReason;
        this.decidedAt = decidedAt;
        this.decisionKey = decisionKey;
    }

    public Long getCaseId() {
        return caseId;
    }

    public long getReviewId() {
        return reviewId;
    }

    public long getVersionId() {
        return versionId;
    }

    public DecisionState getState() {
        return state;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public String getDecisionKey() {
        return decisionKey;
    }
}
