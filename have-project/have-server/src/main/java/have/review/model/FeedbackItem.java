package have.review.model;

/** 보완 요청 항목 (클래스 다이어그램 v3의 FeedbackItem, 테이블 feedback_item). 담당 B. 수정 요청 때 1개 이상. */
public class FeedbackItem {

    private Long feedbackItemId;
    private final long reviewId;
    private final String targetSection;
    private final String content;

    public FeedbackItem(Long feedbackItemId, long reviewId, String targetSection, String content) {
        this.feedbackItemId = feedbackItemId;
        this.reviewId = reviewId;
        this.targetSection = targetSection;
        this.content = content;
    }

    public Long getFeedbackItemId() {
        return feedbackItemId;
    }

    public void setFeedbackItemId(long feedbackItemId) {
        this.feedbackItemId = feedbackItemId;
    }

    public long getReviewId() {
        return reviewId;
    }

    public String getTargetSection() {
        return targetSection;
    }

    public String getContent() {
        return content;
    }
}
