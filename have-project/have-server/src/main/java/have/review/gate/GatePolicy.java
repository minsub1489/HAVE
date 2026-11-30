package have.review.gate;

import java.util.List;

import have.common.code.RiskLevel;
import have.review.model.Challenge;
import have.review.model.Evaluation;
import have.review.model.RiskAssessment;

/**
 * 위험 등급 기준과 전략 선택 (전략 패턴의 Context, 클래스 다이어그램 v3의 GatePolicy, 테이블 gate_policy). 담당 B, B4 · B9.
 * 합계가 highMinTotal 이상이면 HIGH, mediumMinTotal 이상이면 MEDIUM, 그 밖에는 LOW. 경계는 이 행(GP-2026-1: 4 · 7)에서 읽는다.
 */
public class GatePolicy {

    /** 지금 쓰는 기준 버전(시드) */
    public static final String CURRENT_VERSION = "GP-2026-1";

    private final String policyVersion;
    private final int mediumMinTotal;
    private final int highMinTotal;

    public GatePolicy(String policyVersion, int mediumMinTotal, int highMinTotal) {
        this.policyVersion = policyVersion;
        this.mediumMinTotal = mediumMinTotal;
        this.highMinTotal = highMinTotal;
    }

    public String getPolicyVersion() {
        return policyVersion;
    }

    public int getMediumMinTotal() {
        return mediumMinTotal;
    }

    public int getHighMinTotal() {
        return highMinTotal;
    }

    /** 합계로 등급을 정한다. 저장하지 않는다. */
    public RiskLevel getLevel(int total) {
        if (total >= highMinTotal) {
            return RiskLevel.HIGH;
        }
        if (total >= mediumMinTotal) {
            return RiskLevel.MEDIUM;
        }
        return RiskLevel.LOW;
    }

    /** 위험 평가에 맞는 전략. 클래스 다이어그램 v3의 selectFor(risk). */
    public GateStrategy selectFor(RiskAssessment risk) {
        return getStrategy(getLevel(risk.getTotal()));
    }

    /** 위험 평가에 맞는 과제를 만든다(아직 저장하지 않음). 클래스 다이어그램 v3의 assignTasks(risk). */
    public List<Challenge> assignTasks(RiskAssessment risk, long requestId) {
        return selectFor(risk).createTasks(requestId);
    }

    /** 평가가 그 위험 평가의 통과 기준을 넘는가. 클래스 다이어그램 v3의 judge(rs). */
    public boolean judge(RiskAssessment risk, List<Evaluation> evaluations) {
        return selectFor(risk).judge(evaluations);
    }

    public static GateStrategy getStrategy(RiskLevel level) {
        return switch (level) {
            case LOW -> new LowRiskGate();
            case MEDIUM -> new MediumRiskGate();
            case HIGH -> new HighRiskGate();
        };
    }
}
