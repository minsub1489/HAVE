package have.persistence.work;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.persistence.TableMapping;
import have.work.model.AiToolUsage;

import org.springframework.stereotype.Component;

/** AiToolUsage ↔ ai_tool_usage 저장 대응 (가이드라인 5.5, 항목 A10). */
@Component
public class AiToolUsageMapping implements TableMapping<AiToolUsage> {

    @Override
    public Class<AiToolUsage> getType() {
        return AiToolUsage.class;
    }

    @Override
    public String getTableName() {
        return "ai_tool_usage";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("version_id", "tool_seq");
    }

    @Override
    public boolean isGeneratedKey() {
        return false;
    }

    @Override
    public Map<String, Object> getColumns(AiToolUsage entity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("version_id", entity.getVersionId());
        row.put("tool_seq", entity.getToolSeq());
        row.put("tool_name", entity.getToolName());
        row.put("model_name", entity.getModelName());
        row.put("usage_method", entity.getUsageMethod());
        row.put("contribution", entity.getContribution());
        return row;
    }

    @Override
    public AiToolUsage getEntity(Map<String, Object> row) {
        return new AiToolUsage(
                RowValues.getLong(row, "version_id"),
                RowValues.getInteger(row, "tool_seq"),
                RowValues.getString(row, "tool_name"),
                RowValues.getString(row, "model_name"),
                RowValues.getString(row, "usage_method"),
                RowValues.getString(row, "contribution"));
    }

    @Override
    public AiToolUsage setGeneratedKey(AiToolUsage entity, long key) {
        throw new UnsupportedOperationException("ai_tool_usage는 자동 번호 테이블이 아닙니다");
    }
}
