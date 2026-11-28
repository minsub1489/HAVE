package have.review.gate;

import java.util.List;

import have.common.code.ChallengeKind;
import have.common.code.RiskLevel;

/** 보통 위험(합계 4~6): 설명하기 + 조건 바꾸기, 4점 중 3점 (전략 패턴의 ConcreteStrategy). 담당 B, B4. */
public class MediumRiskGate extends GateStrategy {

    @Override
    public RiskLevel getLevel() {
        return RiskLevel.MEDIUM;
    }

    @Override
    public List<ChallengeKind> getKinds() {
        return List.of(ChallengeKind.TEACH_BACK, ChallengeKind.WHAT_IF);
    }

    @Override
    public int getMinScore() {
        return 3;
    }
}
