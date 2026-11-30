package have.persistence.review;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.common.code.RequestState;
import have.persistence.TableMapping;
import have.review.model.ReviewRequest;

import org.springframework.stereotype.Component;

/** ReviewRequest ↔ review_request 테이블의 저장 대응 (가이드라인 5.5). 담당 B, B9. 검토 요청. */
@Component
public class ReviewRequestMapping implements TableMapping<ReviewRequest> {

    @Override
    public Class<ReviewRequest> getType() {
        return ReviewRequest.class;
    }

    @Override
    public String getTableName() {
        return "review_request";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("request_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    @Override
    public Map<String, Object> getColumns(ReviewRequest e) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("request_id", e.getRequestId());
        row.put("version_id", e.getVersionId());
        row.put("assessment_seq", e.getAssessmentSeq());
        row.put("reviewer_id", e.getReviewerId());
        row.put("state", e.getState() == null ? null : e.getState().name());
        row.put("message", e.getMessage());
        row.put("due_date", e.getDueDate());
        row.put("requested_at", e.getRequestedAt());
        return row;
    }

    @Override
    public ReviewRequest getEntity(Map<String, Object> row) {
        return new ReviewRequest(row.get("request_id") == null ? null : ((Number) row.get("request_id")).longValue(),
                ((Number) row.get("version_id")).longValue(),
                ((Number) row.get("assessment_seq")).intValue(),
                ((Number) row.get("reviewer_id")).longValue(),
                row.get("state") == null ? null : RequestState.valueOf((String) row.get("state")),
                (String) row.get("message"),
                (LocalDate) row.get("due_date"),
                (Instant) row.get("requested_at"));
    }

    @Override
    public ReviewRequest setGeneratedKey(ReviewRequest e, long key) {
        e.setRequestId(key);
        return e;
    }
}
