package have.persistence.review;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.common.code.ConfidenceLevel;
import have.persistence.TableMapping;
import have.review.model.ChallengeResponse;

import org.springframework.stereotype.Component;

/** ChallengeResponse ↔ challenge_response 테이블의 저장 대응 (가이드라인 5.5). 담당 B, B9. 과제 답변. */
@Component
public class ChallengeResponseMapping implements TableMapping<ChallengeResponse> {

    @Override
    public Class<ChallengeResponse> getType() {
        return ChallengeResponse.class;
    }

    @Override
    public String getTableName() {
        return "challenge_response";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("response_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    @Override
    public Map<String, Object> getColumns(ChallengeResponse e) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("response_id", e.getResponseId());
        row.put("challenge_id", e.getChallengeId());
        row.put("answer", e.getAnswer());
        row.put("confidence", e.getConfidence() == null ? null : e.getConfidence().name());
        row.put("submitted_at", e.getSubmittedAt());
        return row;
    }

    @Override
    public ChallengeResponse getEntity(Map<String, Object> row) {
        return new ChallengeResponse(row.get("response_id") == null ? null : ((Number) row.get("response_id")).longValue(),
                ((Number) row.get("challenge_id")).longValue(),
                (String) row.get("answer"),
                row.get("confidence") == null ? null : ConfidenceLevel.valueOf((String) row.get("confidence")),
                (Instant) row.get("submitted_at"));
    }

    @Override
    public ChallengeResponse setGeneratedKey(ChallengeResponse e, long key) {
        e.setResponseId(key);
        return e;
    }
}
