package have.persistence.review;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.persistence.TableMapping;
import have.review.model.ReviewCheck;

import org.springframework.stereotype.Component;

/** ReviewCheck ↔ review_check 테이블의 저장 대응 (가이드라인 5.5). 담당 B, B9. 체크 결과. 복합 키 (review_id, item_id). */
@Component
public class ReviewCheckMapping implements TableMapping<ReviewCheck> {

    @Override
    public Class<ReviewCheck> getType() {
        return ReviewCheck.class;
    }

    @Override
    public String getTableName() {
        return "review_check";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("review_id", "item_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return false;
    }

    @Override
    public Map<String, Object> getColumns(ReviewCheck e) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("review_id", e.getReviewId());
        row.put("item_id", e.getItemId());
        row.put("checked", e.isChecked());
        return row;
    }

    @Override
    public ReviewCheck getEntity(Map<String, Object> row) {
        return new ReviewCheck(((Number) row.get("review_id")).longValue(),
                ((Number) row.get("item_id")).longValue(),
                (Boolean) row.get("checked"));
    }

    @Override
    public ReviewCheck setGeneratedKey(ReviewCheck e, long key) {
        throw new UnsupportedOperationException("review_check는 자동 번호 테이블이 아닙니다");
    }
}
