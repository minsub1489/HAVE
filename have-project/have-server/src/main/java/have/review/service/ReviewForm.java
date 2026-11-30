package have.review.service;

import java.util.ArrayList;
import java.util.List;

/** 검토 결정 본문 (docs/api.md 5.10 · 5.11). 담당 B, B8. 평가는 challengeId로, 체크는 itemId로 가리킨다. */
public class ReviewForm {

    private List<EvaluationInput> evaluations = new ArrayList<>();
    private List<CheckInput> checks = new ArrayList<>();
    private String memo;

    public ReviewForm() {
    }

    public ReviewForm(List<EvaluationInput> evaluations, List<CheckInput> checks, String memo) {
        this.evaluations = evaluations;
        this.checks = checks;
        this.memo = memo;
    }

    public List<EvaluationInput> getEvaluations() {
        return evaluations;
    }

    public void setEvaluations(List<EvaluationInput> evaluations) {
        this.evaluations = evaluations;
    }

    public List<CheckInput> getChecks() {
        return checks;
    }

    public void setChecks(List<CheckInput> checks) {
        this.checks = checks;
    }

    public String getMemo() {
        return memo;
    }

    public void setMemo(String memo) {
        this.memo = memo;
    }

    /** 과제 하나의 평가 */
    public static class EvaluationInput {

        private Long challengeId;
        private Integer score;
        private String reason;
        private Boolean critical;

        public EvaluationInput() {
        }

        public EvaluationInput(Long challengeId, Integer score, String reason, Boolean critical) {
            this.challengeId = challengeId;
            this.score = score;
            this.reason = reason;
            this.critical = critical;
        }

        public Long getChallengeId() {
            return challengeId;
        }

        public void setChallengeId(Long challengeId) {
            this.challengeId = challengeId;
        }

        public Integer getScore() {
            return score;
        }

        public void setScore(Integer score) {
            this.score = score;
        }

        public String getReason() {
            return reason;
        }

        public void setReason(String reason) {
            this.reason = reason;
        }

        public Boolean getCritical() {
            return critical;
        }

        public void setCritical(Boolean critical) {
            this.critical = critical;
        }
    }

    /** 체크리스트 한 항목의 확인 여부 */
    public static class CheckInput {

        private Long itemId;
        private Boolean checked;

        public CheckInput() {
        }

        public CheckInput(Long itemId, Boolean checked) {
            this.itemId = itemId;
            this.checked = checked;
        }

        public Long getItemId() {
            return itemId;
        }

        public void setItemId(Long itemId) {
            this.itemId = itemId;
        }

        public Boolean getChecked() {
            return checked;
        }

        public void setChecked(Boolean checked) {
            this.checked = checked;
        }
    }
}
