package have.persistence.review;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.common.code.ReviewDecision;
import have.persistence.TableMapping;
import have.review.model.Feedback;

import org.springframework.stereotype.Component;

/** Feedback ↔ feedback 테이블의 저장 대응 (가이드라인 5.5). 담당 B, B9. 검토 의견 · 판정. 키는 검토 회차 ID. */
@Component
public class FeedbackMapping implements TableMapping<Feedback> {

    @Override
    public Class<Feedback> getType() {
        return Feedback.class;
    }

    @Override
    public String getTableName() {
        return "feedback";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("review_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return false;
    }

    @Override
    public Map<String, Object> getColumns(Feedback e) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("review_id", e.getReviewId());
        row.put("evaluation_summary", e.getEvaluationSummary());
        row.put("comment", e.getComment());
        row.put("decision", e.getDecision() == null ? null : e.getDecision().name());
        return row;
    }

    @Override
    public Feedback getEntity(Map<String, Object> row) {
        return new Feedback(((Number) row.get("review_id")).longValue(),
                (String) row.get("evaluation_summary"),
                (String) row.get("comment"),
                row.get("decision") == null ? null : ReviewDecision.valueOf((String) row.get("decision")));
    }

    @Override
    public Feedback setGeneratedKey(Feedback e, long key) {
        throw new UnsupportedOperationException("feedback는 자동 번호 테이블이 아닙니다");
    }
}
