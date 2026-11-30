package have.persistence.work;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.persistence.TableMapping;
import have.work.model.VersionEvidence;

import org.springframework.stereotype.Component;

/** VersionEvidence ↔ version_evidence 저장 대응 (가이드라인 5.5, 항목 A10). */
@Component
public class VersionEvidenceMapping implements TableMapping<VersionEvidence> {

    @Override
    public Class<VersionEvidence> getType() {
        return VersionEvidence.class;
    }

    @Override
    public String getTableName() {
        return "version_evidence";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("version_id", "evidence_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return false;
    }

    @Override
    public Map<String, Object> getColumns(VersionEvidence entity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("version_id", entity.getVersionId());
        row.put("evidence_id", entity.getEvidenceId());
        return row;
    }

    @Override
    public VersionEvidence getEntity(Map<String, Object> row) {
        return new VersionEvidence(
                RowValues.getLong(row, "version_id"),
                RowValues.getLong(row, "evidence_id"));
    }

    @Override
    public VersionEvidence setGeneratedKey(VersionEvidence entity, long key) {
        throw new UnsupportedOperationException("version_evidence는 자동 번호 테이블이 아닙니다");
    }
}
