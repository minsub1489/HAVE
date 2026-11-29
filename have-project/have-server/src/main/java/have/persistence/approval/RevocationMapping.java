package have.persistence.approval;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.approval.Revocation;
import have.persistence.TableMapping;

import org.springframework.stereotype.Component;

@Component
public class RevocationMapping implements TableMapping<Revocation> {

    @Override
    public Class<Revocation> getType() {
        return Revocation.class;
    }

    @Override
    public String getTableName() {
        return "revocation";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("revocation_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    @Override
    public Map<String, Object> getColumns(Revocation entity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("revocation_id", entity.getRevocationId());
        row.put("approval_id", entity.getApprovalId());
        row.put("actor_id", entity.getActorId());
        row.put("reason", entity.getReason());
        row.put("revoked_at", entity.getRevokedAt());
        row.put("request_key", entity.getRequestKey());
        return row;
    }

    @Override
    public Revocation getEntity(Map<String, Object> row) {
        return new Revocation((Long) row.get("revocation_id"),
                (Long) row.get("approval_id"),
                (Long) row.get("actor_id"),
                (String) row.get("reason"),
                (Instant) row.get("revoked_at"),
                (String) row.get("request_key"));
    }

    @Override
    public Revocation setGeneratedKey(Revocation entity, long key) {
        Map<String, Object> row = getColumns(entity);
        row.put("revocation_id", key);
        return getEntity(row);
    }
}
