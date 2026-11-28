package have.review.model;

import java.time.Instant;
import java.time.LocalDate;

import have.common.code.RequestState;

/**
 * 검토 요청 (클래스 다이어그램 v3의 ReviewRequest, 테이블 review_request). 담당 B.
 * 최종 승인자는 이 테이블에 열이 없고 WORK_MEMBER(APPROVER)에만 있다(검토자 · 최종 승인자는 작업마다 한 명).
 * 버전마다 진행 중(REQUESTED · IN_REVIEW)인 요청은 하나뿐이다(DB의 uq_review_request_active).
 */
public class ReviewRequest {

    private Long requestId;
    private final long versionId;
    private final int assessmentSeq;
    private final long reviewerId;
    private RequestState state;
    private final String message;
    private final LocalDate dueDate;
    private final Instant requestedAt;

    public ReviewRequest(Long requestId, long versionId, int assessmentSeq, long reviewerId, RequestState state, String message,
            LocalDate dueDate, Instant requestedAt) {
        this.requestId = requestId;
        this.versionId = versionId;
        this.assessmentSeq = assessmentSeq;
        this.reviewerId = reviewerId;
        this.state = state;
        this.message = message;
        this.dueDate = dueDate;
        this.requestedAt = requestedAt;
    }

    public Long getRequestId() {
        return requestId;
    }

    /** 저장할 때 붙은 자동 번호를 넣는다(저장 대응만 쓴다) */
    public void setRequestId(long requestId) {
        this.requestId = requestId;
    }

    public long getVersionId() {
        return versionId;
    }

    public int getAssessmentSeq() {
        return assessmentSeq;
    }

    public long getReviewerId() {
        return reviewerId;
    }

    public RequestState getState() {
        return state;
    }

    public void setState(RequestState state) {
        this.state = state;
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

    /** 진행 중(검토 요청됨 · 검토 중)인가 */
    public boolean isActive() {
        return state == RequestState.REQUESTED || state == RequestState.IN_REVIEW;
    }
}
