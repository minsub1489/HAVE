package have.work.model;

import java.time.Instant;

/**
 * 보완 항목에 대한 작성자의 답변 (FEEDBACK_RESPONSE). 재제출(UC05) 때 저장한다.
 * 저장 대응은 have.persistence.work.FeedbackResponseMapping이다(가이드라인 5.5).
 */
public class FeedbackResponse {

    private final long feedbackItemId;
    private final boolean applied;
    private final String response;
    private final Instant respondedAt;

    public FeedbackResponse(long feedbackItemId, boolean applied, String response, Instant respondedAt) {
        this.feedbackItemId = feedbackItemId;
        this.applied = applied;
        this.response = response;
        this.respondedAt = respondedAt;
    }

    /** 03의 FEEDBACK_ITEM.feedback_item_id */
    public long getFeedbackItemId() {
        return feedbackItemId;
    }

    /** 반영했는가 */
    public boolean isApplied() {
        return applied;
    }

    public String getResponse() {
        return response;
    }

    public Instant getRespondedAt() {
        return respondedAt;
    }
}
