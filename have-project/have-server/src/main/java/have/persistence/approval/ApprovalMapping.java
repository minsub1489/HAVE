package have.persistence.approval;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.approval.Approval;
import have.persistence.TableMapping;

import org.springframework.stereotype.Component;

@Component
public class ApprovalMapping implements TableMapping<Approval> {

    @Override
    public Class<Approval> getType() {
        return Approval.class;
    }

    @Override
    public String getTableName() {
        return "approval";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("approval_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    @Override
    public Map<String, Object> getColumns(Approval entity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("approval_id", entity.getApprovalId());
        row.put("case_id", entity.getCaseId());
        row.put("approver_id", entity.getApproverId());
        row.put("approved_at", entity.getApprovedAt());
        return row;
    }

    @Override
    public Approval getEntity(Map<String, Object> row) {
        return new Approval((Long) row.get("approval_id"),
                (Long) row.get("case_id"),
                (Long) row.get("approver_id"),
                (Instant) row.get("approved_at"));
    }

    @Override
    public Approval setGeneratedKey(Approval entity, long key) {
        Map<String, Object> row = getColumns(entity);
        row.put("approval_id", key);
        return getEntity(row);
    }
}
