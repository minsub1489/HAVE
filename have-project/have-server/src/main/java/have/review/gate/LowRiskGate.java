package have.review.gate;

import java.util.List;

import have.common.code.ChallengeKind;
import have.common.code.RiskLevel;

/** 저위험(합계 0~3): 설명하기 1개, 2점 중 2점 (전략 패턴의 ConcreteStrategy). 담당 B, B4. */
public class LowRiskGate extends GateStrategy {

    @Override
    public RiskLevel getLevel() {
        return RiskLevel.LOW;
    }

    @Override
    public List<ChallengeKind> getKinds() {
        return List.of(ChallengeKind.TEACH_BACK);
    }

    @Override
    public int getMinScore() {
        return 2;
    }
}
