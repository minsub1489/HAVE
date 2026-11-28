package have.review.model;

/** 검토 회차별 체크 결과 (클래스 다이어그램 v3의 ReviewCheck, 테이블 review_check). 담당 B. 키 (review_id, item_id). */
public class ReviewCheck {

    private final long reviewId;
    private final long itemId;
    private final boolean checked;

    public ReviewCheck(long reviewId, long itemId, boolean checked) {
        this.reviewId = reviewId;
        this.itemId = itemId;
        this.checked = checked;
    }

    public long getReviewId() {
        return reviewId;
    }

    public long getItemId() {
        return itemId;
    }

    public boolean isChecked() {
        return checked;
    }
}
