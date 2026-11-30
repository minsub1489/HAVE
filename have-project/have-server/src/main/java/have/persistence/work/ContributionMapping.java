package have.persistence.work;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.common.code.ActorType;
import have.common.code.ContributionStage;
import have.persistence.TableMapping;
import have.work.model.Contribution;

import org.springframework.stereotype.Component;

/** Contribution ↔ contribution 저장 대응 (가이드라인 5.5, 항목 A10). */
@Component
public class ContributionMapping implements TableMapping<Contribution> {

    @Override
    public Class<Contribution> getType() {
        return Contribution.class;
    }

    @Override
    public String getTableName() {
        return "contribution";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("version_id", "record_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return false;
    }

    @Override
    public Map<String, Object> getColumns(Contribution entity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("version_id", entity.getVersionId());
        row.put("record_id", entity.getRecordId());
        row.put("stage", RowValues.getName(entity.getStage()));
        row.put("actor_type", RowValues.getName(entity.getActorType()));
        row.put("note", entity.getNote());
        row.put("created_at", entity.getCreatedAt());
        return row;
    }

    @Override
    public Contribution getEntity(Map<String, Object> row) {
        return new Contribution(
                RowValues.getLong(row, "version_id"),
                RowValues.getInteger(row, "record_id"),
                RowValues.getCode(row, "stage", ContributionStage.class),
                RowValues.getCode(row, "actor_type", ActorType.class),
                RowValues.getString(row, "note"),
                RowValues.getInstant(row, "created_at"));
    }

    @Override
    public Contribution setGeneratedKey(Contribution entity, long key) {
        throw new UnsupportedOperationException("contribution는 자동 번호 테이블이 아닙니다");
    }
}
