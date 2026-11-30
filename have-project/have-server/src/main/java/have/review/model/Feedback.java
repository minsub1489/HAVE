package have.review.model;

import have.common.code.ReviewDecision;

/**
 * 검토 의견 · 판정 (클래스 다이어그램 v3의 Feedback, 테이블 feedback). 담당 B. 검토 회차마다 하나, 결정 뒤에만 생긴다.
 * 화면의 메모 한 칸을 REVIEW.memo와 comment에 같이 넣고, evaluationSummary는 서버가 만든다(열린 항목 5).
 */
public class Feedback {

    private final long reviewId;
    private final String evaluationSummary;
    private final String comment;
    private final ReviewDecision decision;

    public Feedback(long reviewId, String evaluationSummary, String comment, ReviewDecision decision) {
        this.reviewId = reviewId;
        this.evaluationSummary = evaluationSummary;
        this.comment = comment;
        this.decision = decision;
    }

    public long getReviewId() {
        return reviewId;
    }

    public String getEvaluationSummary() {
        return evaluationSummary;
    }

    public String getComment() {
        return comment;
    }

    public ReviewDecision getDecision() {
        return decision;
    }
}
