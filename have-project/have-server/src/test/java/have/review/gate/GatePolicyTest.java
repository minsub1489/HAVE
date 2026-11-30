package have.review.gate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import have.common.code.ChallengeKind;
import have.common.code.RiskLevel;
import have.review.model.Challenge;
import have.review.model.Evaluation;
import have.review.model.RiskAssessment;

import org.junit.jupiter.api.Test;

/** 위험 등급 기준과 전략 3종(B4, 전략 패턴)의 확인. 기준은 GP-2026-1(경계 4 · 7). */
class GatePolicyTest {

    private final GatePolicy policy = new GatePolicy("GP-2026-1", 4, 7);

    private static RiskAssessment risk(int a, int b, int c, int d) {
        return new RiskAssessment(21L, 1, "GP-2026-1", a, b, c, d, "근거");
    }

    private static Evaluation eval(int score, boolean critical) {
        return new Evaluation(1L, score, "근거", critical);
    }

    @Test
    void 경계_4와_7에서_등급이_바뀐다() {
        assertEquals(RiskLevel.LOW, policy.getLevel(0));
        assertEquals(RiskLevel.LOW, policy.getLevel(3));
        assertEquals(RiskLevel.MEDIUM, policy.getLevel(4));
        assertEquals(RiskLevel.MEDIUM, policy.getLevel(6));
        assertEquals(RiskLevel.HIGH, policy.getLevel(7));
        assertEquals(RiskLevel.HIGH, policy.getLevel(10));
    }

    @Test
    void 경계는_기준_행에서_읽는다() {
        GatePolicy other = new GatePolicy("GP-TEST", 2, 5);
        assertEquals(RiskLevel.MEDIUM, other.getLevel(2));
        assertEquals(RiskLevel.HIGH, other.getLevel(5));
    }

    @Test
    void 등급마다_과제_수와_통과_점수가_다르다() {
        GateStrategy low = policy.selectFor(risk(1, 1, 1, 0));
        assertEquals("LowRiskGate", low.getName());
        assertEquals(List.of(ChallengeKind.TEACH_BACK), low.getKinds());
        assertEquals(2, low.getMinScore());
        assertEquals(2, low.getMaxScore());

        GateStrategy medium = policy.selectFor(risk(2, 2, 1, 0));
        assertEquals("MediumRiskGate", medium.getName());
        assertEquals(List.of(ChallengeKind.TEACH_BACK, ChallengeKind.WHAT_IF), medium.getKinds());
        assertEquals(3, medium.getMinScore());
        assertEquals(4, medium.getMaxScore());

        GateStrategy high = policy.selectFor(risk(3, 3, 1, 0));
        assertEquals("HighRiskGate", high.getName());
        assertEquals(List.of(ChallengeKind.TEACH_BACK, ChallengeKind.FAULT_INJECTION, ChallengeKind.WHAT_IF), high.getKinds());
        assertEquals(5, high.getMinScore());
        assertEquals(6, high.getMaxScore());
    }

    @Test
    void 과제는_종류별_문장과_채점_기준을_담아_만든다() {
        List<Challenge> tasks = policy.assignTasks(risk(3, 3, 2, 2), 31L);
        assertEquals(3, tasks.size());
        assertEquals(31L, tasks.get(0).getRequestId());
        assertEquals("이 결과물의 핵심 주장과 근거를, 결과물을 보지 않은 팀원에게 설명하듯 적어 주세요.", tasks.get(0).getPrompt());
        assertEquals(ChallengeKind.FAULT_INJECTION, tasks.get(1).getKind());
        assertTrue(tasks.stream().allMatch(t -> t.getRubric() != null && !t.getRubric().isBlank() && t.getChallengeId() == null));
    }

    @Test
    void 통과는_점수_합계와_치명_오류로_판정한다() {
        RiskAssessment medium = risk(2, 2, 0, 0);
        assertTrue(policy.judge(medium, List.of(eval(2, false), eval(1, false))));
        assertFalse(policy.judge(medium, List.of(eval(1, false), eval(1, false))), "4점 중 2점은 모자람");
        assertFalse(policy.judge(medium, List.of(eval(2, false), eval(2, true))), "치명 오류가 있으면 통과 못 함");
        assertFalse(policy.judge(medium, List.of(eval(2, false))), "과제 수와 평가 수가 다름");
        assertFalse(policy.judge(medium, Arrays.asList(eval(2, false), null)), "빈 평가");

        assertTrue(policy.judge(risk(0, 0, 0, 0), List.of(eval(2, false))));
        assertFalse(policy.judge(risk(0, 0, 0, 0), List.of(eval(1, false))), "낮음은 2점 중 2점");
        assertTrue(policy.judge(risk(3, 3, 2, 2), List.of(eval(2, false), eval(2, false), eval(1, false))));
        assertFalse(policy.judge(risk(3, 3, 2, 2), List.of(eval(2, false), eval(1, false), eval(1, false))), "높음은 6점 중 5점");
    }
}
