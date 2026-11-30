package have.approval;

import java.time.Instant;
import java.util.List;

import have.auth.User;
import have.common.code.ApprovalEffect;
import have.common.code.DecisionState;

public record ApprovalCaseResponse(long caseId, long workId, long versionId, int versionNo, long reviewId,
        DecisionState state, String rejectionReason, Instant decidedAt, int revision, List<Condition> conditions,
        ApprovalView approval, Long certificateId) {

    public record Condition(String key, boolean ok, String label) {
    }

    public record UserRef(long userId, String name) {
        public static UserRef from(User user) {
            return new UserRef(user.getUserId(), user.getName());
        }
    }

    public record RevocationView(long revocationId, UserRef actor, String reason, Instant revokedAt) {
    }

    public record ApprovalView(long approvalId, UserRef approver, Instant approvedAt, ApprovalEffect effect,
            RevocationView revocation) {
    }
}
