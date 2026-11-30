package have.persistence.work;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.persistence.TableMapping;
import have.work.model.RevisionDraftFile;

import org.springframework.stereotype.Component;

/** RevisionDraftFile ↔ revision_draft_file 저장 대응 (가이드라인 5.5, 항목 A10). */
@Component
public class RevisionDraftFileMapping implements TableMapping<RevisionDraftFile> {

    @Override
    public Class<RevisionDraftFile> getType() {
        return RevisionDraftFile.class;
    }

    @Override
    public String getTableName() {
        return "revision_draft_file";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("revision_id", "file_seq");
    }

    @Override
    public boolean isGeneratedKey() {
        return false;
    }

    @Override
    public Map<String, Object> getColumns(RevisionDraftFile entity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("revision_id", entity.getRevisionId());
        row.put("file_seq", entity.getFileSeq());
        row.put("file_uri", entity.getFileUri());
        return row;
    }

    @Override
    public RevisionDraftFile getEntity(Map<String, Object> row) {
        return new RevisionDraftFile(
                RowValues.getLong(row, "revision_id"),
                RowValues.getInteger(row, "file_seq"),
                RowValues.getString(row, "file_uri"));
    }

    @Override
    public RevisionDraftFile setGeneratedKey(RevisionDraftFile entity, long key) {
        throw new UnsupportedOperationException("revision_draft_file는 자동 번호 테이블이 아닙니다");
    }
}
