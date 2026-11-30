package have.review.service;

import java.util.List;

import have.common.code.ChallengeKind;
import have.common.code.RiskLevel;
import have.review.gate.GatePolicy;
import have.review.gate.GateStrategy;
import have.review.model.RiskAssessment;

/** 위험 평가 응답 (docs/api.md 2.3의 risk, 5.1의 응답). 담당 B, B4. total · level · gate는 저장하지 않고 계산한 값이다. */
public class RiskInfo {

    private final RiskAssessment risk;
    private final RiskLevel level;
    private final Gate gate;

    public RiskInfo(RiskAssessment risk, GatePolicy policy) {
        this.risk = risk;
        this.level = policy.getLevel(risk.getTotal());
        this.gate = new Gate(policy.selectFor(risk));
    }

    public int getAssessmentSeq() {
        return risk.getAssessmentSeq();
    }

    public String getPolicyVersion() {
        return risk.getPolicyVersion();
    }

    public int getAiUsageScore() {
        return risk.getAiUsageScore();
    }

    public int getImportanceScore() {
        return risk.getImportanceScore();
    }

    public int getEvidenceGapScore() {
        return risk.getEvidenceGapScore();
    }

    public int getPastFailureScore() {
        return risk.getPastFailureScore();
    }

    public String getRationale() {
        return risk.getRationale();
    }

    public int getTotal() {
        return risk.getTotal();
    }

    public RiskLevel getLevel() {
        return level;
    }

    public Gate getGate() {
        return gate;
    }

    /** 등급에 맞는 이해 확인 규칙 */
    public static class Gate {

        private final GateStrategy strategy;

        public Gate(GateStrategy strategy) {
            this.strategy = strategy;
        }

        public String getStrategy() {
            return strategy.getName();
        }

        public List<ChallengeKind> getKinds() {
            return strategy.getKinds();
        }

        public int getMinScore() {
            return strategy.getMinScore();
        }

        public int getMaxScore() {
            return strategy.getMaxScore();
        }
    }
}
