package have.review;

import have.common.code.ReviewDecision;

/**
 * IReviewResult.getConfirmedResult가 돌려주는 확정된 검토 결과. 11/28 고정.
 * 11/30에 수치 필드 5개를 더했다(2단계 가이드라인 결정 3). 03이 채우지 않으면 null이고, 04는 null이 아닐 때만 승인 조건 문구에 보여 준다.
 */
public class ConfirmedResult {

    private final long reviewId;
    private final long requestId;
    private final long versionId;
    private final long reviewerId;
    private final ReviewDecision decision;
    private final String reviewDigest;
    private final Integer totalScore;
    private final Integer maxScore;
    private final Integer passScore;
    private final Integer checkedCount;
    private final Integer checklistCount;

    /** 수치 없이 만든다(수치 필드는 모두 null) */
    public ConfirmedResult(long reviewId, long requestId, long versionId, long reviewerId, ReviewDecision decision, String reviewDigest) {
        this(reviewId, requestId, versionId, reviewerId, decision, reviewDigest, null, null, null, null, null);
    }

    public ConfirmedResult(long reviewId, long requestId, long versionId, long reviewerId, ReviewDecision decision, String reviewDigest,
            Integer totalScore, Integer maxScore, Integer passScore, Integer checkedCount, Integer checklistCount) {
        this.reviewId = reviewId;
        this.requestId = requestId;
        this.versionId = versionId;
        this.reviewerId = reviewerId;
        this.decision = decision;
        this.reviewDigest = reviewDigest;
        this.totalScore = totalScore;
        this.maxScore = maxScore;
        this.passScore = passScore;
        this.checkedCount = checkedCount;
        this.checklistCount = checklistCount;
    }

    /** 평가 점수의 합. 03이 채우지 않았으면 null */
    public Integer getTotalScore() {
        return totalScore;
    }

    /** 만점(과제 수 × 2). 없으면 null */
    public Integer getMaxScore() {
        return maxScore;
    }

    /** 위험 등급의 통과 기준 점수(낮음 2 · 보통 3 · 높음 5). 없으면 null */
    public Integer getPassScore() {
        return passScore;
    }

    /** 체크한 필수 체크리스트 항목 수. 없으면 null */
    public Integer getCheckedCount() {
        return checkedCount;
    }

    /** 필수 체크리스트 항목 수. 없으면 null */
    public Integer getChecklistCount() {
        return checklistCount;
    }

    public long getReviewId() {
        return reviewId;
    }

    public long getRequestId() {
        return requestId;
    }

    public long getVersionId() {
        return versionId;
    }

    public long getReviewerId() {
        return reviewerId;
    }

    public ReviewDecision getDecision() {
        return decision;
    }

    /** 검토 내용 전체의 SHA-256 (REVIEW.review_digest). 승인 증명서에 들어간다 */
    public String getReviewDigest() {
        return reviewDigest;
    }
}
