package have.persistence.approval;

import java.util.List;
import java.util.Map;

import have.approval.Approval;
import have.approval.ApprovalCase;
import have.approval.OutboxEvent;
import have.approval.Revocation;
import have.common.code.DeliveryState;
import have.persistence.IPersistence;
import have.persistence.Repository;

@org.springframework.stereotype.Repository
public class ApprovalRepository extends Repository<ApprovalCase> {

    public ApprovalRepository(IPersistence persistence) {
        super(persistence, ApprovalCase.class);
    }

    public ApprovalCase getByVersion(long versionId) {
        return getByCondition(Map.of("version_id", versionId)).stream().findFirst().orElse(null);
    }

    public ApprovalCase getByDecisionKey(String key) {
        return getByCondition(Map.of("decision_key", key)).stream().findFirst().orElse(null);
    }

    public Approval saveApproval(Approval approval) {
        return impl.save(approval);
    }

    public Approval getApproval(long approvalId) {
        return impl.getById(Approval.class, approvalId);
    }

    public Approval getApprovalByCase(long caseId) {
        return impl.getByCondition(Approval.class, Map.of("case_id", caseId)).stream().findFirst().orElse(null);
    }

    public Revocation saveRevocation(Revocation revocation) {
        return impl.save(revocation);
    }

    public Revocation getRevocationByKey(String key) {
        return impl.getByCondition(Revocation.class, Map.of("request_key", key))
                .stream().findFirst().orElse(null);
    }

    public Revocation getRevocation(long approvalId) {
        return impl.getByCondition(Revocation.class, Map.of("approval_id", approvalId))
                .stream().findFirst().orElse(null);
    }

    public OutboxEvent saveIssue(OutboxEvent event) {
        return impl.save(event);
    }

    public OutboxEvent getIssue(long certificateId) {
        return impl.getByCondition(OutboxEvent.class, Map.of("certificate_id", certificateId))
                .stream().findFirst().orElse(null);
    }

    public List<OutboxEvent> getPendingIssues() {
        return impl.getByCondition(OutboxEvent.class, Map.of("delivery_state", DeliveryState.PENDING.name()));
    }
}
