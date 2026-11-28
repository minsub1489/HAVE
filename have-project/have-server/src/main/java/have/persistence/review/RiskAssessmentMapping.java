package have.persistence.review;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.persistence.TableMapping;
import have.review.model.RiskAssessment;

import org.springframework.stereotype.Component;

/** RiskAssessment ↔ risk_assessment 테이블의 저장 대응 (가이드라인 5.5). 담당 B, B9. 위험 평가. 복합 키 (version_id, assessment_seq). */
@Component
public class RiskAssessmentMapping implements TableMapping<RiskAssessment> {

    @Override
    public Class<RiskAssessment> getType() {
        return RiskAssessment.class;
    }

    @Override
    public String getTableName() {
        return "risk_assessment";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("version_id", "assessment_seq");
    }

    @Override
    public boolean isGeneratedKey() {
        return false;
    }

    @Override
    public Map<String, Object> getColumns(RiskAssessment e) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("version_id", e.getVersionId());
        row.put("assessment_seq", e.getAssessmentSeq());
        row.put("policy_version", e.getPolicyVersion());
        row.put("ai_usage_score", e.getAiUsageScore());
        row.put("importance_score", e.getImportanceScore());
        row.put("evidence_gap_score", e.getEvidenceGapScore());
        row.put("past_failure_score", e.getPastFailureScore());
        row.put("rationale", e.getRationale());
        return row;
    }

    @Override
    public RiskAssessment getEntity(Map<String, Object> row) {
        return new RiskAssessment(((Number) row.get("version_id")).longValue(),
                ((Number) row.get("assessment_seq")).intValue(),
                (String) row.get("policy_version"),
                ((Number) row.get("ai_usage_score")).intValue(),
                ((Number) row.get("importance_score")).intValue(),
                ((Number) row.get("evidence_gap_score")).intValue(),
                ((Number) row.get("past_failure_score")).intValue(),
                (String) row.get("rationale"));
    }

    @Override
    public RiskAssessment setGeneratedKey(RiskAssessment e, long key) {
        throw new UnsupportedOperationException("risk_assessment는 자동 번호 테이블이 아닙니다");
    }
}
