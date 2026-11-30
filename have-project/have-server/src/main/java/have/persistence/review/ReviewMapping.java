package have.persistence.review;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.common.code.ReviewState;
import have.persistence.TableMapping;
import have.review.model.Review;

import org.springframework.stereotype.Component;

/** Review ↔ review 테이블의 저장 대응 (가이드라인 5.5). 담당 B, B9. 검토 회차. */
@Component
public class ReviewMapping implements TableMapping<Review> {

    @Override
    public Class<Review> getType() {
        return Review.class;
    }

    @Override
    public String getTableName() {
        return "review";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("review_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    @Override
    public Map<String, Object> getColumns(Review e) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("review_id", e.getReviewId());
        row.put("request_id", e.getRequestId());
        row.put("state", e.getState() == null ? null : e.getState().name());
        row.put("memo", e.getMemo());
        row.put("review_digest", e.getReviewDigest());
        return row;
    }

    @Override
    public Review getEntity(Map<String, Object> row) {
        return new Review(row.get("review_id") == null ? null : ((Number) row.get("review_id")).longValue(),
                ((Number) row.get("request_id")).longValue(),
                row.get("state") == null ? null : ReviewState.valueOf((String) row.get("state")),
                (String) row.get("memo"),
                (String) row.get("review_digest"));
    }

    @Override
    public Review setGeneratedKey(Review e, long key) {
        e.setReviewId(key);
        return e;
    }
}
