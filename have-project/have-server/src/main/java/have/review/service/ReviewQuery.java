package have.review.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.auth.User;
import have.common.ApiException;
import have.common.code.MemberRole;
import have.persistence.review.ReviewRepository;
import have.review.gate.GatePolicy;
import have.review.model.ChecklistItem;
import have.review.model.Feedback;
import have.review.model.Review;
import have.review.model.ReviewCheck;
import have.review.model.ReviewRequest;
import have.review.model.RiskAssessment;
import have.work.ReviewTarget;

import org.springframework.stereotype.Component;

/**
 * 03 Review 서비스들이 함께 쓰는 조회 · 권한 확인 도우미. 담당 B.
 * 응답 모양(docs/api.md 2.3 · 2.4)을 한 곳에서 만들고, 사용자 이름은 01의 IAuthorization.getMembers로만 얻는다(01의 테이블을 읽지 않음).
 */
@Component
public class ReviewQuery {

    static final String FORBIDDEN = "이 작업에 대한 권한이 없어요.";
    static final String REQUEST_NOT_FOUND = "검토 요청을 찾을 수 없어요.";

    private final IAuthorization authorization;
    private final ReviewRepository reviews;

    public ReviewQuery(IAuthorization authorization, ReviewRepository reviews) {
        this.authorization = authorization;
        this.reviews = reviews;
    }

    /** 지금 요청의 로그인 사용자 ID. 로그인하지 않았으면 401(IAuthorization.getCurrentUser). */
    public long getCurrentUserId() {
        return authorization.getCurrentUser().getUserId();
    }

    /** 그 작업에서 그 행동을 할 수 없으면 403. 내용은 드러내지 않는다. */
    public void setAuthorized(long userId, long workId, AuthAction action) {
        if (!authorization.isAuthorized(userId, workId, action)) {
            throw ApiException.forbidden(FORBIDDEN);
        }
    }

    /** 검토 요청. 없으면 404. */
    public ReviewRequest getRequest(long requestId) {
        ReviewRequest request = reviews.getById(requestId);
        if (request == null) {
            throw ApiException.notFound(REQUEST_NOT_FOUND);
        }
        return request;
    }

    /** 위험 평가의 기준 행. 시드가 없으면 서버 설정 오류다. */
    public GatePolicy getPolicy(String policyVersion) {
        GatePolicy policy = reviews.getPolicy(policyVersion);
        if (policy == null) {
            throw new IllegalStateException("위험 등급 기준이 없습니다: " + policyVersion + " (시드 02_review_codes.sql · ReviewSeed)");
        }
        return policy;
    }

    public RiskInfo getRiskInfo(RiskAssessment risk) {
        return new RiskInfo(risk, getPolicy(risk.getPolicyVersion()));
    }

    /** 그 작업에서 그 역할을 가진 사람 중 userId인 사람의 요약. 이름을 찾지 못하면 이름 없이 돌려준다. */
    public UserRef getUserRef(long workId, MemberRole role, long userId) {
        for (User user : authorization.getMembers(workId, role)) {
            if (user.getUserId() == userId) {
                return new UserRef(userId, user.getName());
            }
        }
        return new UserRef(userId, null);
    }

    /** 그 작업의 최종 승인자 요약. 아직 없으면 null. */
    public UserRef getApproverRef(long workId) {
        List<User> approvers = authorization.getMembers(workId, MemberRole.APPROVER);
        return approvers.isEmpty() ? null : new UserRef(approvers.get(0).getUserId(), approvers.get(0).getName());
    }

    /** 검토 요청 응답(docs/api.md 2.3)을 만든다. */
    public ReviewRequestInfo getRequestInfo(ReviewRequest request, ReviewTarget target) {
        RiskAssessment risk = reviews.getRisk(request.getVersionId(), request.getAssessmentSeq());
        return new ReviewRequestInfo(request.getRequestId(), target.getWorkId(), request.getVersionId(), target.getVersionNo(),
                request.getState(), getUserRef(target.getWorkId(), MemberRole.REVIEWER, request.getReviewerId()),
                getApproverRef(target.getWorkId()), request.getMessage(), request.getDueDate(), request.getRequestedAt(),
                risk == null ? null : getRiskInfo(risk), getReviewInfo(request.getRequestId()));
    }

    /** 검토 회차 응답(docs/api.md 2.4). 검토를 시작하지 않았으면 null. */
    public ReviewRequestInfo.ReviewInfo getReviewInfo(long requestId) {
        Review review = reviews.getReview(requestId);
        if (review == null) {
            return null;
        }
        Map<Long, Boolean> checked = reviews.getChecks(review.getReviewId()).stream()
                .collect(Collectors.toMap(ReviewCheck::getItemId, ReviewCheck::isChecked));
        List<ReviewRequestInfo.CheckInfo> checks = new ArrayList<>();
        for (ChecklistItem item : reviews.getChecklistItems()) {
            checks.add(new ReviewRequestInfo.CheckInfo(item.getItemId(), item.getCriterion(), item.isRequired(),
                    checked.getOrDefault(item.getItemId(), false)));
        }
        Feedback feedback = reviews.getFeedback(review.getReviewId());
        ReviewRequestInfo.FeedbackInfo feedbackInfo = feedback == null ? null
                : new ReviewRequestInfo.FeedbackInfo(feedback.getDecision(), feedback.getEvaluationSummary(), feedback.getComment(),
                        reviews.getFeedbackItems(review.getReviewId()).stream()
                                .map(i -> new ReviewRequestInfo.FeedbackItemInfo(i.getFeedbackItemId(), i.getTargetSection(), i.getContent()))
                                .toList());
        return new ReviewRequestInfo.ReviewInfo(review.getReviewId(), review.getState(), review.getMemo(), review.getReviewDigest(),
                checks, feedbackInfo);
    }
}
