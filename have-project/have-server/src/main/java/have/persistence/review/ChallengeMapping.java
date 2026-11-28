package have.persistence.review;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.common.code.ChallengeKind;
import have.persistence.TableMapping;
import have.review.model.Challenge;

import org.springframework.stereotype.Component;

/** Challenge ↔ challenge 테이블의 저장 대응 (가이드라인 5.5). 담당 B, B9. 이해 확인 과제. */
@Component
public class ChallengeMapping implements TableMapping<Challenge> {

    @Override
    public Class<Challenge> getType() {
        return Challenge.class;
    }

    @Override
    public String getTableName() {
        return "challenge";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("challenge_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    @Override
    public Map<String, Object> getColumns(Challenge e) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("challenge_id", e.getChallengeId());
        row.put("request_id", e.getRequestId());
        row.put("kind", e.getKind() == null ? null : e.getKind().name());
        row.put("prompt", e.getPrompt());
        row.put("rubric", e.getRubric());
        return row;
    }

    @Override
    public Challenge getEntity(Map<String, Object> row) {
        return new Challenge(row.get("challenge_id") == null ? null : ((Number) row.get("challenge_id")).longValue(),
                ((Number) row.get("request_id")).longValue(),
                row.get("kind") == null ? null : ChallengeKind.valueOf((String) row.get("kind")),
                (String) row.get("prompt"),
                (String) row.get("rubric"));
    }

    @Override
    public Challenge setGeneratedKey(Challenge e, long key) {
        e.setChallengeId(key);
        return e;
    }
}
