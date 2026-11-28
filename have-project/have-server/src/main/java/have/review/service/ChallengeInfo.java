package have.review.service;

import java.time.Instant;

import have.common.code.ChallengeKind;
import have.common.code.ConfidenceLevel;

/**
 * 이해 확인 과제 응답 (docs/api.md 5.5). 담당 B, B6.
 * rubric은 검토자에게만, evaluation은 검토자에게는 언제나 작성자에게는 검토가 끝난 뒤에만 값을 준다.
 * reference(재제출 때 이전 답변)는 2단계(B14)에서 채운다. 지금은 언제나 null이다.
 */
public class ChallengeInfo {

    private final long challengeId;
    private final ChallengeKind kind;
    private final String prompt;
    private final String rubric;
    private final ResponseInfo response;
    private final EvaluationInfo evaluation;

    public ChallengeInfo(long challengeId, ChallengeKind kind, String prompt, String rubric, ResponseInfo response, EvaluationInfo evaluation) {
        this.challengeId = challengeId;
        this.kind = kind;
        this.prompt = prompt;
        this.rubric = rubric;
        this.response = response;
        this.evaluation = evaluation;
    }

    public long getChallengeId() {
        return challengeId;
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

    public ResponseInfo getResponse() {
        return response;
    }

    public EvaluationInfo getEvaluation() {
        return evaluation;
    }

    public Object getReference() {
        return null;
    }

    /** 답변. submittedAt이 null이면 임시 저장 상태 */
    public static class ResponseInfo {

        private final long responseId;
        private final String answer;
        private final ConfidenceLevel confidence;
        private final Instant submittedAt;

        public ResponseInfo(long responseId, String answer, ConfidenceLevel confidence, Instant submittedAt) {
            this.responseId = responseId;
            this.answer = answer;
            this.confidence = confidence;
            this.submittedAt = submittedAt;
        }

        public long getResponseId() {
            return responseId;
        }

        public String getAnswer() {
            return answer;
        }

        public ConfidenceLevel getConfidence() {
            return confidence;
        }

        public Instant getSubmittedAt() {
            return submittedAt;
        }
    }

    /** 검토자의 평가 */
    public static class EvaluationInfo {

        private final int score;
        private final String reason;
        private final boolean critical;

        public EvaluationInfo(int score, String reason, boolean critical) {
            this.score = score;
            this.reason = reason;
            this.critical = critical;
        }

        public int getScore() {
            return score;
        }

        public String getReason() {
            return reason;
        }

        public boolean isCritical() {
            return critical;
        }
    }
}
