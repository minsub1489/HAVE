package have.persistence.work;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import have.persistence.TableMapping;
import have.work.model.Work;

import org.springframework.stereotype.Component;

/** Work ↔ work 저장 대응 (가이드라인 5.5, 항목 A10). */
@Component
public class WorkMapping implements TableMapping<Work> {

    @Override
    public Class<Work> getType() {
        return Work.class;
    }

    @Override
    public String getTableName() {
        return "work";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("work_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    @Override
    public Map<String, Object> getColumns(Work entity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("work_id", entity.getWorkId());
        row.put("owner_id", entity.getOwnerId());
        row.put("title", entity.getTitle());
        row.put("ai_disclosure_draft", entity.getAiDisclosureDraft());
        return row;
    }

    @Override
    public Work getEntity(Map<String, Object> row) {
        return new Work(
                RowValues.getLong(row, "work_id"),
                RowValues.getLong(row, "owner_id"),
                RowValues.getString(row, "title"),
                RowValues.getString(row, "ai_disclosure_draft"));
    }

    @Override
    public Work setGeneratedKey(Work entity, long key) {
        return new Work(key, entity.getOwnerId(), entity.getTitle(), entity.getAiDisclosureDraft());
    }

    @Override
    public Set<String> getJsonColumns() {
        return Set.of("ai_disclosure_draft");
    }
}
