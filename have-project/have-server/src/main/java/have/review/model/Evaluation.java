package have.review.model;

/** 과제 평가 (클래스 다이어그램 v3의 Evaluation, 테이블 evaluation). 담당 B. 답변마다 하나. 점수 0~2, 치명 오류 여부. */
public class Evaluation {

    private final long responseId;
    private final int score;
    private final String reason;
    private final boolean critical;

    public Evaluation(long responseId, int score, String reason, boolean critical) {
        this.responseId = responseId;
        this.score = score;
        this.reason = reason;
        this.critical = critical;
    }

    public long getResponseId() {
        return responseId;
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
