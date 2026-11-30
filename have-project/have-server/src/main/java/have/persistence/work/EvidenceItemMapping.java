package have.persistence.work;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.common.code.EvidenceType;
import have.persistence.TableMapping;
import have.work.model.EvidenceItem;

import org.springframework.stereotype.Component;

/** EvidenceItem ↔ evidence_item 저장 대응 (가이드라인 5.5, 항목 A10). */
@Component
public class EvidenceItemMapping implements TableMapping<EvidenceItem> {

    @Override
    public Class<EvidenceItem> getType() {
        return EvidenceItem.class;
    }

    @Override
    public String getTableName() {
        return "evidence_item";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("evidence_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    @Override
    public Map<String, Object> getColumns(EvidenceItem entity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("evidence_id", entity.getEvidenceId());
        row.put("type", RowValues.getName(entity.getType()));
        row.put("title", entity.getTitle());
        row.put("uri", entity.getUri());
        row.put("file_hash", entity.getFileHash());
        return row;
    }

    @Override
    public EvidenceItem getEntity(Map<String, Object> row) {
        return new EvidenceItem(
                RowValues.getLong(row, "evidence_id"),
                RowValues.getCode(row, "type", EvidenceType.class),
                RowValues.getString(row, "title"),
                RowValues.getString(row, "uri"),
                RowValues.getString(row, "file_hash"));
    }

    @Override
    public EvidenceItem setGeneratedKey(EvidenceItem entity, long key) {
        return new EvidenceItem(key, entity.getType(), entity.getTitle(), entity.getUri(), entity.getFileHash());
    }
}
