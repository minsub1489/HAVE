package have.persistence.work;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.persistence.TableMapping;
import have.work.model.AiDisclosure;

import org.springframework.stereotype.Component;

/** AiDisclosure ↔ ai_disclosure 저장 대응 (가이드라인 5.5, 항목 A10). */
@Component
public class AiDisclosureMapping implements TableMapping<AiDisclosure> {

    @Override
    public Class<AiDisclosure> getType() {
        return AiDisclosure.class;
    }

    @Override
    public String getTableName() {
        return "ai_disclosure";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("version_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return false;
    }

    @Override
    public Map<String, Object> getColumns(AiDisclosure entity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("version_id", entity.getVersionId());
        row.put("usage_scope", entity.getUsageScope());
        row.put("no_ai_used", entity.isNoAiUsed());
        return row;
    }

    @Override
    public AiDisclosure getEntity(Map<String, Object> row) {
        return new AiDisclosure(
                RowValues.getLong(row, "version_id"),
                RowValues.getString(row, "usage_scope"),
                RowValues.getBoolean(row, "no_ai_used"));
    }

    @Override
    public AiDisclosure setGeneratedKey(AiDisclosure entity, long key) {
        throw new UnsupportedOperationException("ai_disclosure는 자동 번호 테이블이 아닙니다");
    }
}
