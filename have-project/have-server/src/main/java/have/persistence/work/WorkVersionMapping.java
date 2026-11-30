package have.persistence.work;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.common.code.WorkStatus;
import have.persistence.TableMapping;
import have.work.model.WorkVersion;

import org.springframework.stereotype.Component;

/** WorkVersion ↔ work_version 저장 대응 (가이드라인 5.5, 항목 A10). */
@Component
public class WorkVersionMapping implements TableMapping<WorkVersion> {

    @Override
    public Class<WorkVersion> getType() {
        return WorkVersion.class;
    }

    @Override
    public String getTableName() {
        return "work_version";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("version_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    @Override
    public Map<String, Object> getColumns(WorkVersion entity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("version_id", entity.getVersionId());
        row.put("work_id", entity.getWorkId());
        row.put("version_no", entity.getVersionNo());
        row.put("file_hash", entity.getFileHash());
        row.put("file_uri", entity.getFileUri());
        row.put("status", RowValues.getName(entity.getStatus()));
        row.put("change_reason", entity.getChangeReason());
        row.put("created_at", entity.getCreatedAt());
        row.put("revision", entity.getRevision());
        return row;
    }

    @Override
    public WorkVersion getEntity(Map<String, Object> row) {
        return new WorkVersion(
                RowValues.getLong(row, "version_id"),
                RowValues.getLong(row, "work_id"),
                RowValues.getInteger(row, "version_no"),
                RowValues.getString(row, "file_hash"),
                RowValues.getString(row, "file_uri"),
                RowValues.getCode(row, "status", WorkStatus.class),
                RowValues.getString(row, "change_reason"),
                RowValues.getInstant(row, "created_at"),
                RowValues.getInteger(row, "revision"));
    }

    @Override
    public WorkVersion setGeneratedKey(WorkVersion entity, long key) {
        return new WorkVersion(key, entity.getWorkId(), entity.getVersionNo(), entity.getFileHash(), entity.getFileUri(), entity.getStatus(), entity.getChangeReason(), entity.getCreatedAt(), entity.getRevision());
    }
}
