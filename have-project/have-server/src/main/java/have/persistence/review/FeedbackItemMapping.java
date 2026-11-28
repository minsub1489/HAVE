package have.persistence.review;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.persistence.TableMapping;
import have.review.model.FeedbackItem;

import org.springframework.stereotype.Component;

/** FeedbackItem ↔ feedback_item 테이블의 저장 대응 (가이드라인 5.5). 담당 B, B9. 보완 요청 항목. */
@Component
public class FeedbackItemMapping implements TableMapping<FeedbackItem> {

    @Override
    public Class<FeedbackItem> getType() {
        return FeedbackItem.class;
    }

    @Override
    public String getTableName() {
        return "feedback_item";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("feedback_item_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    @Override
    public Map<String, Object> getColumns(FeedbackItem e) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("feedback_item_id", e.getFeedbackItemId());
        row.put("review_id", e.getReviewId());
        row.put("target_section", e.getTargetSection());
        row.put("content", e.getContent());
        return row;
    }

    @Override
    public FeedbackItem getEntity(Map<String, Object> row) {
        return new FeedbackItem(row.get("feedback_item_id") == null ? null : ((Number) row.get("feedback_item_id")).longValue(),
                ((Number) row.get("review_id")).longValue(),
                (String) row.get("target_section"),
                (String) row.get("content"));
    }

    @Override
    public FeedbackItem setGeneratedKey(FeedbackItem e, long key) {
        e.setFeedbackItemId(key);
        return e;
    }
}
