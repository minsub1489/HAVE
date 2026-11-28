package have.review.model;

import have.common.code.ChallengeKind;

/** 이해 확인 과제 (테이블 challenge). 담당 B. 검토 요청 때 위험 등급의 전략(GateStrategy)이 배정한다. rubric은 검토자에게만 보인다. */
public class Challenge {

    private Long challengeId;
    private final long requestId;
    private final ChallengeKind kind;
    private final String prompt;
    private final String rubric;

    public Challenge(Long challengeId, long requestId, ChallengeKind kind, String prompt, String rubric) {
        this.challengeId = challengeId;
        this.requestId = requestId;
        this.kind = kind;
        this.prompt = prompt;
        this.rubric = rubric;
    }

    public Long getChallengeId() {
        return challengeId;
    }

    public void setChallengeId(long challengeId) {
        this.challengeId = challengeId;
    }

    public long getRequestId() {
        return requestId;
    }

    public ChallengeKind getKind() {
        return kind;
    }

    public String getPrompt() {
        return prompt;
    }

    public String getRubric() {
        return rubric;
    }
}
