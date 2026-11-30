package have.review.gate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import have.common.code.ChallengeKind;
import have.common.code.RiskLevel;
import have.review.model.Challenge;
import have.review.model.Evaluation;

/**
 * 위험 등급별 이해 확인 규칙 (전략 패턴의 Strategy, 디자인 패턴 문서 8장). 담당 B, B4.
 * 등급마다 배정할 과제 종류와 통과 점수가 다르다. 과제당 만점은 2점이다.
 * 과제 문장은 확장 프로그램 1.1.0의 CHALLENGE_KINDS와 같다.
 */
public abstract class GateStrategy {

    /** 과제 하나의 만점 */
    public static final int MAX_SCORE_PER_TASK = 2;

    private static final Map<ChallengeKind, String> PROMPTS = Map.of(
            ChallengeKind.TEACH_BACK, "이 결과물의 핵심 주장과 근거를, 결과물을 보지 않은 팀원에게 설명하듯 적어 주세요.",
            ChallengeKind.FAULT_INJECTION, "결과물에서 AI가 틀리게 작성했거나 틀릴 수 있었던 부분 한 곳을 골라, 무엇이 문제였고 어떤 근거로 바로잡았는지 적어 주세요.",
            ChallengeKind.WHAT_IF, "핵심 가정이나 입력 조건 하나가 달라진다면 결론이 어떻게 바뀌는지 설명해 주세요.");

    private static final Map<ChallengeKind, String> RUBRICS = Map.of(
            ChallengeKind.TEACH_BACK, "2점: 핵심 주장과 근거를 결과물과 맞게 설명함 / 1점: 주장이나 근거 중 하나만 맞게 설명함 / 0점: 결과물과 맞지 않거나 설명하지 못함",
            ChallengeKind.FAULT_INJECTION, "2점: 실제 오류(또는 오류 가능성)와 바로잡은 근거를 구체적으로 적음 / 1점: 오류는 짚었으나 근거가 부족함 / 0점: 오류를 찾지 못했거나 근거가 틀림",
            ChallengeKind.WHAT_IF, "2점: 바뀐 조건이 결론에 미치는 영향을 근거와 함께 설명함 / 1점: 영향은 말했으나 근거가 부족함 / 0점: 결론과의 관계를 설명하지 못함");

    /** 이 전략의 위험 등급 */
    public abstract RiskLevel getLevel();

    /** 배정할 과제 종류(순서대로) */
    public abstract List<ChallengeKind> getKinds();

    /** 통과에 필요한 점수 합계 */
    public abstract int getMinScore();

    /** 전략 이름(응답의 risk.gate.strategy). 클래스 이름과 같다 */
    public String getName() {
        return getClass().getSimpleName();
    }

    /** 만점 = 과제 수 × 2 */
    public int getMaxScore() {
        return getKinds().size() * MAX_SCORE_PER_TASK;
    }

    /** 검토 요청에 배정할 과제를 만든다(아직 저장하지 않음). 클래스 다이어그램 v3의 createTasks(risk). */
    public List<Challenge> createTasks(long requestId) {
        List<Challenge> tasks = new ArrayList<>();
        for (ChallengeKind kind : getKinds()) {
            tasks.add(new Challenge(null, requestId, kind, getPrompt(kind), getRubric(kind)));
        }
        return tasks;
    }

    /** 평가가 통과 기준을 넘는가: 과제마다 평가가 있고, 합계 ≥ 통과 점수이고, 치명 오류가 없다. 클래스 다이어그램 v3의 judge(rs). */
    public boolean judge(List<Evaluation> evaluations) {
        if (evaluations == null || evaluations.size() != getKinds().size()) {
            return false;
        }
        int total = 0;
        for (Evaluation evaluation : evaluations) {
            if (evaluation == null || evaluation.isCritical()) {
                return false;
            }
            total += evaluation.getScore();
        }
        return total >= getMinScore();
    }

    public static String getPrompt(ChallengeKind kind) {
        return PROMPTS.get(kind);
    }

    public static String getRubric(ChallengeKind kind) {
        return RUBRICS.get(kind);
    }
}
