package have.review.gate;

import java.util.List;

import have.common.code.ChallengeKind;
import have.common.code.RiskLevel;

/** 고위험(합계 7~10): 설명하기 + 오류 찾기 + 조건 바꾸기, 6점 중 5점, 치명 오류 없음 (전략 패턴의 ConcreteStrategy). 담당 B, B4. */
public class HighRiskGate extends GateStrategy {

    @Override
    public RiskLevel getLevel() {
        return RiskLevel.HIGH;
    }

    @Override
    public List<ChallengeKind> getKinds() {
        return List.of(ChallengeKind.TEACH_BACK, ChallengeKind.FAULT_INJECTION, ChallengeKind.WHAT_IF);
    }

    @Override
    public int getMinScore() {
        return 5;
    }
}
