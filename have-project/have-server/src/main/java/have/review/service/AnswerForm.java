package have.review.service;

import java.util.ArrayList;
import java.util.List;

import have.common.code.ConfidenceLevel;

/** 이해 확인 답변 본문 (docs/api.md 5.6 · 5.7). 담당 B, B6. 과제는 challengeId로 가리킨다. */
public class AnswerForm {

    private List<Answer> answers = new ArrayList<>();

    public AnswerForm() {
    }

    public AnswerForm(List<Answer> answers) {
        this.answers = answers;
    }

    public List<Answer> getAnswers() {
        return answers;
    }

    public void setAnswers(List<Answer> answers) {
        this.answers = answers;
    }

    /** 과제 하나의 답변 */
    public static class Answer {

        private Long challengeId;
        private String answer;
        private ConfidenceLevel confidence;

        public Answer() {
        }

        public Answer(Long challengeId, String answer, ConfidenceLevel confidence) {
            this.challengeId = challengeId;
            this.answer = answer;
            this.confidence = confidence;
        }

        public Long getChallengeId() {
            return challengeId;
        }

        public void setChallengeId(Long challengeId) {
            this.challengeId = challengeId;
        }

        public String getAnswer() {
            return answer;
        }

        public void setAnswer(String answer) {
            this.answer = answer;
        }

        public ConfidenceLevel getConfidence() {
            return confidence;
        }

        public void setConfidence(ConfidenceLevel confidence) {
            this.confidence = confidence;
        }
    }
}
