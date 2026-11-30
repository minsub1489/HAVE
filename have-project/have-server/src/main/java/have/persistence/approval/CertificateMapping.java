package have.persistence.approval;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import have.certificate.Certificate;
import have.certificate.CertificatePayload;
import have.common.code.SigningState;
import have.persistence.TableMapping;

import org.springframework.stereotype.Component;

@Component
public class CertificateMapping implements TableMapping<Certificate> {

    @Override
    public Class<Certificate> getType() {
        return Certificate.class;
    }

    @Override
    public String getTableName() {
        return "certificate";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("certificate_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    @Override
    public Map<String, Object> getColumns(Certificate entity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("certificate_id", entity.getCertificateId());
        row.put("approval_id", entity.getApprovalId());
        row.put("immutable_payload", entity.getImmutablePayload());
        row.put("signing_state", entity.getSigningState().name());
        row.put("signature", entity.getSignature());
        row.put("key_id", entity.getKeyId());
        row.put("issued_at", entity.getIssuedAt());
        row.put("serial", CertificatePayload.getSerial(entity));
        return row;
    }

    @Override
    public Certificate getEntity(Map<String, Object> row) {
        return new Certificate((Long) row.get("certificate_id"),
                (Long) row.get("approval_id"),
                (String) row.get("immutable_payload"),
                SigningState.valueOf((String) row.get("signing_state")),
                (String) row.get("signature"),
                (String) row.get("key_id"),
                (Instant) row.get("issued_at"));
    }

    @Override
    public Certificate setGeneratedKey(Certificate entity, long key) {
        Map<String, Object> row = getColumns(entity);
        row.put("certificate_id", key);
        return getEntity(row);
    }

    @Override
    public Set<String> getJsonColumns() {
        return Set.of("immutable_payload");
    }
}
