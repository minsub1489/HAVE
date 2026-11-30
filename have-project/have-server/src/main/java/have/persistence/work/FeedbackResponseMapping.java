package have.persistence.work;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.persistence.TableMapping;
import have.work.model.FeedbackResponse;

import org.springframework.stereotype.Component;

/** FeedbackResponse ↔ feedback_response 저장 대응 (가이드라인 5.5, 항목 A10). */
@Component
public class FeedbackResponseMapping implements TableMapping<FeedbackResponse> {

    @Override
    public Class<FeedbackResponse> getType() {
        return FeedbackResponse.class;
    }

    @Override
    public String getTableName() {
        return "feedback_response";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("feedback_item_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return false;
    }

    @Override
    public Map<String, Object> getColumns(FeedbackResponse entity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("feedback_item_id", entity.getFeedbackItemId());
        row.put("applied", entity.isApplied());
        row.put("response", entity.getResponse());
        row.put("responded_at", entity.getRespondedAt());
        return row;
    }

    @Override
    public FeedbackResponse getEntity(Map<String, Object> row) {
        return new FeedbackResponse(
                RowValues.getLong(row, "feedback_item_id"),
                RowValues.getBoolean(row, "applied"),
                RowValues.getString(row, "response"),
                RowValues.getInstant(row, "responded_at"));
    }

    @Override
    public FeedbackResponse setGeneratedKey(FeedbackResponse entity, long key) {
        throw new UnsupportedOperationException("feedback_response는 자동 번호 테이블이 아닙니다");
    }
}
