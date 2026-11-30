package have.persistence.work;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.common.code.RevisionState;
import have.persistence.TableMapping;
import have.work.model.Revision;

import org.springframework.stereotype.Component;

/** Revision ↔ revision 저장 대응 (가이드라인 5.5, 항목 A10). */
@Component
public class RevisionMapping implements TableMapping<Revision> {

    @Override
    public Class<Revision> getType() {
        return Revision.class;
    }

    @Override
    public String getTableName() {
        return "revision";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("revision_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    @Override
    public Map<String, Object> getColumns(Revision entity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("revision_id", entity.getRevisionId());
        row.put("version_id", entity.getVersionId());
        row.put("review_id", entity.getReviewId());
        row.put("case_id", entity.getCaseId());
        row.put("submitted_version_id", entity.getSubmittedVersionId());
        row.put("state", RowValues.getName(entity.getState()));
        row.put("due_date", entity.getDueDate());
        row.put("change_note", entity.getChangeNote());
        row.put("response", entity.getResponse());
        return row;
    }

    @Override
    public Revision getEntity(Map<String, Object> row) {
        return new Revision(
                RowValues.getLong(row, "revision_id"),
                RowValues.getLong(row, "version_id"),
                RowValues.getLong(row, "review_id"),
                RowValues.getLong(row, "case_id"),
                RowValues.getLong(row, "submitted_version_id"),
                RowValues.getCode(row, "state", RevisionState.class),
                RowValues.getLocalDate(row, "due_date"),
                RowValues.getString(row, "change_note"),
                RowValues.getString(row, "response"));
    }

    @Override
    public Revision setGeneratedKey(Revision entity, long key) {
        return new Revision(key, entity.getVersionId(), entity.getReviewId(), entity.getCaseId(), entity.getSubmittedVersionId(), entity.getState(), entity.getDueDate(), entity.getChangeNote(), entity.getResponse());
    }
}
