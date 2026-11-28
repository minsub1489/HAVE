package have.review.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import have.common.code.RequestState;
import have.common.code.ReviewDecision;
import have.common.code.ReviewState;

/** 검토 요청 응답 (docs/api.md 2.3 ReviewRequest, 2.4 Review). 담당 B. review는 검토를 시작한 뒤에만 값이 있다. */
public class ReviewRequestInfo {

    private final long requestId;
    private final long workId;
    private final long versionId;
    private final int versionNo;
    private final RequestState state;
    private final UserRef reviewer;
    private final UserRef approver;
    private final String message;
    private final LocalDate dueDate;
    private final Instant requestedAt;
    private final RiskInfo risk;
    private final ReviewInfo review;

    public ReviewRequestInfo(long requestId, long workId, long versionId, int versionNo, RequestState state, UserRef reviewer,
            UserRef approver, String message, LocalDate dueDate, Instant requestedAt, RiskInfo risk, ReviewInfo review) {
        this.requestId = requestId;
        this.workId = workId;
        this.versionId = versionId;
        this.versionNo = versionNo;
        this.state = state;
        this.reviewer = reviewer;
        this.approver = approver;
        this.message = message;
        this.dueDate = dueDate;
        this.requestedAt = requestedAt;
        this.risk = risk;
        this.review = review;
    }

    public long getRequestId() {
        return requestId;
    }

    public long getWorkId() {
        return workId;
    }

    public long getVersionId() {
        return versionId;
    }

    public int getVersionNo() {
        return versionNo;
    }

    public RequestState getState() {
        return state;
    }

    public UserRef getReviewer() {
        return reviewer;
    }

    public UserRef getApprover() {
        return approver;
    }

    public String getMessage() {
        return message;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public RiskInfo getRisk() {
        return risk;
    }

    public ReviewInfo getReview() {
        return review;
    }

    /** 검토 회차 (docs/api.md 2.4) */
    public static class ReviewInfo {

        private final long reviewId;
        private final ReviewState state;
        private final String memo;
        private final String reviewDigest;
        private final List<CheckInfo> checks;
        private final FeedbackInfo feedback;

        public ReviewInfo(long reviewId, ReviewState state, String memo, String reviewDigest, List<CheckInfo> checks, FeedbackInfo feedback) {
            this.reviewId = reviewId;
            this.state = state;
            this.memo = memo;
            this.reviewDigest = reviewDigest;
            this.checks = checks;
            this.feedback = feedback;
        }

        public long getReviewId() {
            return reviewId;
        }

        public ReviewState getState() {
            return state;
        }

        public String getMemo() {
            return memo;
        }

        public String getReviewDigest() {
            return reviewDigest;
        }

        public List<CheckInfo> getChecks() {
            return checks;
        }

        public FeedbackInfo getFeedback() {
            return feedback;
        }
    }

    /** 체크리스트 한 항목과 확인 여부 */
    public static class CheckInfo {

        private final long itemId;
        private final String criterion;
        private final boolean required;
        private final boolean checked;

        public CheckInfo(long itemId, String criterion, boolean required, boolean checked) {
            this.itemId = itemId;
            this.criterion = criterion;
            this.required = required;
            this.checked = checked;
        }

        public long getItemId() {
            return itemId;
        }

        public String getCriterion() {
            return criterion;
        }

        public boolean isRequired() {
            return required;
        }

        public boolean isChecked() {
            return checked;
        }
    }

    /** 판정과 보완 요청 항목 */
    public static class FeedbackInfo {

        private final ReviewDecision decision;
        private final String evaluationSummary;
        private final String comment;
        private final List<FeedbackItemInfo> items;

        public FeedbackInfo(ReviewDecision decision, String evaluationSummary, String comment, List<FeedbackItemInfo> items) {
            this.decision = decision;
            this.evaluationSummary = evaluationSummary;
            this.comment = comment;
            this.items = items;
        }

        public ReviewDecision getDecision() {
            return decision;
        }

        public String getEvaluationSummary() {
            return evaluationSummary;
        }

        public String getComment() {
            return comment;
        }

        public List<FeedbackItemInfo> getItems() {
            return items;
        }
    }

    /** 보완 요청 항목 하나 */
    public static class FeedbackItemInfo {

        private final long feedbackItemId;
        private final String targetSection;
        private final String content;

        public FeedbackItemInfo(long feedbackItemId, String targetSection, String content) {
            this.feedbackItemId = feedbackItemId;
            this.targetSection = targetSection;
            this.content = content;
        }

        public long getFeedbackItemId() {
            return feedbackItemId;
        }

        public String getTargetSection() {
            return targetSection;
        }

        public String getContent() {
            return content;
        }
    }
}
