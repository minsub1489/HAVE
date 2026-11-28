package have.review.model;

import java.time.Instant;

import have.common.code.ConfidenceLevel;

/** 과제 답변 (클래스 다이어그램 v3의 ChallengeResponse, 테이블 challenge_response). 담당 B. 과제마다 하나. submittedAt이 null이면 임시 저장이다. */
public class ChallengeResponse {

    private Long responseId;
    private final long challengeId;
    private String answer;
    private ConfidenceLevel confidence;
    private Instant submittedAt;

    public ChallengeResponse(Long responseId, long challengeId, String answer, ConfidenceLevel confidence, Instant submittedAt) {
        this.responseId = responseId;
        this.challengeId = challengeId;
        this.answer = answer;
        this.confidence = confidence;
        this.submittedAt = submittedAt;
    }

    public Long getResponseId() {
        return responseId;
    }

    public void setResponseId(long responseId) {
        this.responseId = responseId;
    }

    public long getChallengeId() {
        return challengeId;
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

    public boolean isSubmitted() {
        return submittedAt != null;
    }

    /** 답변을 제출한다(클래스 다이어그램 v3의 submit(answer)). */
    public void submit(String answer, ConfidenceLevel confidence, Instant at) {
        this.answer = answer;
        this.confidence = confidence;
        this.submittedAt = at;
    }

    /** 제출하지 않고 답변만 고친다(임시 저장). */
    public void setAnswer(String answer, ConfidenceLevel confidence) {
        this.answer = answer;
        this.confidence = confidence;
    }
}
