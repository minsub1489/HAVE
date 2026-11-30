package have.persistence.review;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.persistence.TableMapping;
import have.review.model.Evaluation;

import org.springframework.stereotype.Component;

/** Evaluation ↔ evaluation 테이블의 저장 대응 (가이드라인 5.5). 담당 B, B9. 과제 평가. 키는 답변 ID. */
@Component
public class EvaluationMapping implements TableMapping<Evaluation> {

    @Override
    public Class<Evaluation> getType() {
        return Evaluation.class;
    }

    @Override
    public String getTableName() {
        return "evaluation";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("response_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return false;
    }

    @Override
    public Map<String, Object> getColumns(Evaluation e) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("response_id", e.getResponseId());
        row.put("score", e.getScore());
        row.put("reason", e.getReason());
        row.put("critical", e.isCritical());
        return row;
    }

    @Override
    public Evaluation getEntity(Map<String, Object> row) {
        return new Evaluation(((Number) row.get("response_id")).longValue(),
                ((Number) row.get("score")).intValue(),
                (String) row.get("reason"),
                (Boolean) row.get("critical"));
    }

    @Override
    public Evaluation setGeneratedKey(Evaluation e, long key) {
        throw new UnsupportedOperationException("evaluation는 자동 번호 테이블이 아닙니다");
    }
}
