package have.persistence.review;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.persistence.TableMapping;
import have.review.model.ChecklistItem;

import org.springframework.stereotype.Component;

/** ChecklistItem ↔ checklist_item 테이블의 저장 대응 (가이드라인 5.5). 담당 B, B9. 체크리스트 항목. */
@Component
public class ChecklistItemMapping implements TableMapping<ChecklistItem> {

    @Override
    public Class<ChecklistItem> getType() {
        return ChecklistItem.class;
    }

    @Override
    public String getTableName() {
        return "checklist_item";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("item_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    @Override
    public Map<String, Object> getColumns(ChecklistItem e) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("item_id", e.getItemId());
        row.put("criterion", e.getCriterion());
        row.put("required", e.isRequired());
        return row;
    }

    @Override
    public ChecklistItem getEntity(Map<String, Object> row) {
        return new ChecklistItem(row.get("item_id") == null ? null : ((Number) row.get("item_id")).longValue(),
                (String) row.get("criterion"),
                (Boolean) row.get("required"));
    }

    @Override
    public ChecklistItem setGeneratedKey(ChecklistItem e, long key) {
        e.setItemId(key);
        return e;
    }
}
