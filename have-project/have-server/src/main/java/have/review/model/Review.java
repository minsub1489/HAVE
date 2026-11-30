package have.review.model;

import have.common.code.ReviewState;

/**
 * 검토 회차 (클래스 다이어그램 v3의 Review, 테이블 review). 담당 B. 검토 요청마다 하나.
 * reviewDigest는 결정(통과 · 수정 요청)이 끝난 뒤에만 값이 있다(docs/design-changes.md 1.1의 4번).
 */
public class Review {

    private Long reviewId;
    private final long requestId;
    private ReviewState state;
    private String memo;
    private String reviewDigest;

    public Review(Long reviewId, long requestId, ReviewState state, String memo, String reviewDigest) {
        this.reviewId = reviewId;
        this.requestId = requestId;
        this.state = state;
        this.memo = memo == null ? "" : memo;
        this.reviewDigest = reviewDigest;
    }

    public Long getReviewId() {
        return reviewId;
    }

    public void setReviewId(long reviewId) {
        this.reviewId = reviewId;
    }

    public long getRequestId() {
        return requestId;
    }

    public ReviewState getState() {
        return state;
    }

    public void setState(ReviewState state) {
        this.state = state;
    }

    public String getMemo() {
        return memo;
    }

    public void setMemo(String memo) {
        this.memo = memo == null ? "" : memo;
    }

    public String getReviewDigest() {
        return reviewDigest;
    }

    public void setReviewDigest(String reviewDigest) {
        this.reviewDigest = reviewDigest;
    }
}
