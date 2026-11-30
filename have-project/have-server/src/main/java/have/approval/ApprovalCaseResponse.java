package have.approval;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import have.auth.User;
import have.common.code.ApprovalEffect;
import have.common.code.DecisionState;

/** 승인 건 응답 (docs/api.md 2.5). */
public class ApprovalCaseResponse {

    private final long caseId;
    private final long workId;
    private final long versionId;
    private final int versionNo;
    private final long reviewId;
    private final DecisionState state;
    private final String rejectionReason;
    private final Instant decidedAt;
    private final int revision;
    private final List<Condition> conditions;
    private final ApprovalView approval;
    private final Long certificateId;

    public ApprovalCaseResponse(long caseId, long workId, long versionId, int versionNo, long reviewId, DecisionState state,
            String rejectionReason, Instant decidedAt, int revision, List<Condition> conditions, ApprovalView approval,
            Long certificateId) {
        this.caseId = caseId;
        this.workId = workId;
        this.versionId = versionId;
        this.versionNo = versionNo;
        this.reviewId = reviewId;
        this.state = state;
        this.rejectionReason = rejectionReason;
        this.decidedAt = decidedAt;
        this.revision = revision;
        this.conditions = conditions;
        this.approval = approval;
        this.certificateId = certificateId;
    }

    public long getCaseId() {
        return caseId;
    }

    public long getWorkId() {
        return workId;
    }

    public long getVersionId() {
        return versionId;
    }

    public int getVersionNo() {
        return versionNo;
    }

    public long getReviewId() {
        return reviewId;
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

    public int getRevision() {
        return revision;
    }

    public List<Condition> getConditions() {
        return conditions;
    }

    public ApprovalView getApproval() {
        return approval;
    }

    public Long getCertificateId() {
        return certificateId;
    }

    /** 승인 조건 하나. */
    public static class Condition {

        private final String key;
        private final boolean ok;
        private final String label;

        public Condition(String key, boolean ok, String label) {
            this.key = key;
            this.ok = ok;
            this.label = label;
        }

        public String getKey() {
            return key;
        }

        public boolean isOk() {
            return ok;
        }

        public String getLabel() {
            return label;
        }
    }

    /** 사용자 요약. */
    public static class UserRef {

        private final long userId;
        private final String name;

        @JsonCreator
        public UserRef(@JsonProperty("userId") long userId, @JsonProperty("name") String name) {
            this.userId = userId;
            this.name = name;
        }

        public long getUserId() {
            return userId;
        }

        public String getName() {
            return name;
        }

        public static UserRef from(User user) {
            return new UserRef(user.getUserId(), user.getName());
        }
    }

    /** 철회 기록. */
    public static class RevocationView {

        private final long revocationId;
        private final UserRef actor;
        private final String reason;
        private final Instant revokedAt;

        public RevocationView(long revocationId, UserRef actor, String reason, Instant revokedAt) {
            this.revocationId = revocationId;
            this.actor = actor;
            this.reason = reason;
            this.revokedAt = revokedAt;
        }

        public long getRevocationId() {
            return revocationId;
        }

        public UserRef getActor() {
            return actor;
        }

        public String getReason() {
            return reason;
        }

        public Instant getRevokedAt() {
            return revokedAt;
        }
    }

    /** 승인 기록. */
    public static class ApprovalView {

        private final long approvalId;
        private final UserRef approver;
        private final Instant approvedAt;
        private final ApprovalEffect effect;
        private final RevocationView revocation;

        public ApprovalView(long approvalId, UserRef approver, Instant approvedAt, ApprovalEffect effect, RevocationView revocation) {
            this.approvalId = approvalId;
            this.approver = approver;
            this.approvedAt = approvedAt;
            this.effect = effect;
            this.revocation = revocation;
        }

        public long getApprovalId() {
            return approvalId;
        }

        public UserRef getApprover() {
            return approver;
        }

        public Instant getApprovedAt() {
            return approvedAt;
        }

        public ApprovalEffect getEffect() {
            return effect;
        }

        public RevocationView getRevocation() {
            return revocation;
        }
    }
}
