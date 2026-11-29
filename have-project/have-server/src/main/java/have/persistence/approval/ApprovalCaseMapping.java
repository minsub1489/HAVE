package have.persistence.approval;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.approval.ApprovalCase;
import have.common.code.DecisionState;
import have.persistence.TableMapping;

import org.springframework.stereotype.Component;

@Component
public class ApprovalCaseMapping implements TableMapping<ApprovalCase> {

    @Override
    public Class<ApprovalCase> getType() {
        return ApprovalCase.class;
    }

    @Override
    public String getTableName() {
        return "approval_case";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("case_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    @Override
    public Map<String, Object> getColumns(ApprovalCase entity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("case_id", entity.getCaseId());
        row.put("review_id", entity.getReviewId());
        row.put("version_id", entity.getVersionId());
        row.put("state", entity.getState().name());
        row.put("rejection_reason", entity.getRejectionReason());
        row.put("decided_at", entity.getDecidedAt());
        row.put("decision_key", entity.getDecisionKey());
        return row;
    }

    @Override
    public ApprovalCase getEntity(Map<String, Object> row) {
        return new ApprovalCase((Long) row.get("case_id"),
                (Long) row.get("review_id"),
                (Long) row.get("version_id"),
                DecisionState.valueOf((String) row.get("state")),
                (String) row.get("rejection_reason"),
                (Instant) row.get("decided_at"),
                (String) row.get("decision_key"));
    }

    @Override
    public ApprovalCase setGeneratedKey(ApprovalCase entity, long key) {
        Map<String, Object> row = getColumns(entity);
        row.put("case_id", key);
        return getEntity(row);
    }
}
