package have.review;

/**
 * IReviewResult.getFeedbackItems가 돌려주는 보완 요청 항목 한 건. 11/30 고정(2단계 가이드라인 결정 2).
 * 02의 재제출(UC05)이 "모든 보완 항목에 답변했는가"를 확인할 때 쓴다.
 */
public class FeedbackPoint {

    private final long feedbackItemId;
    private final String targetSection;
    private final String content;

    public FeedbackPoint(long feedbackItemId, String targetSection, String content) {
        this.feedbackItemId = feedbackItemId;
        this.targetSection = targetSection;
        this.content = content;
    }

    /** FEEDBACK_ITEM.feedback_item_id. FEEDBACK_RESPONSE의 키이기도 하다 */
    public long getFeedbackItemId() {
        return feedbackItemId;
    }

    /** 대상 구간(예: "3장 2절") */
    public String getTargetSection() {
        return targetSection;
    }

    public String getContent() {
        return content;
    }
}
