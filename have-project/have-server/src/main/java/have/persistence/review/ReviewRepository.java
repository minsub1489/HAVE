package have.persistence.review;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import have.persistence.IPersistence;
import have.persistence.Repository;
import have.review.gate.GatePolicy;
import have.review.model.Challenge;
import have.review.model.ChallengeResponse;
import have.review.model.ChecklistItem;
import have.review.model.Evaluation;
import have.review.model.Feedback;
import have.review.model.FeedbackItem;
import have.review.model.Review;
import have.review.model.ReviewCheck;
import have.review.model.ReviewRequest;
import have.review.model.RiskAssessment;

import org.springframework.stereotype.Component;

/**
 * 03 Review의 저장 계약 (브리지 패턴의 RefinedAbstraction, 디자인 패턴 문서 5장). 담당 B, B9.
 * 검토 테이블 11개(gate_policy ~ feedback_item)를 다룬다. 업무 서비스는 이것만 쓴다.
 * 저장 구현은 순서를 보장하지 않으므로 목록은 여기서 정렬한다(번호 · 순번 순).
 */
@Component
public class ReviewRepository extends Repository<ReviewRequest> {

    public ReviewRepository(IPersistence impl) {
        super(impl, ReviewRequest.class);
    }

    // ── 위험 등급 기준 · 위험 평가 ──

    public GatePolicy getPolicy(String policyVersion) {
        return impl.getById(GatePolicy.class, policyVersion);
    }

    public GatePolicy savePolicy(GatePolicy policy) {
        return impl.save(policy);
    }

    public RiskAssessment saveRisk(RiskAssessment risk) {
        return impl.save(risk);
    }

    /** 그 버전의 위험 평가(순번 순) */
    public List<RiskAssessment> getRisks(long versionId) {
        return impl.getByCondition(RiskAssessment.class, Map.of("version_id", versionId)).stream()
                .sorted(Comparator.comparingInt(RiskAssessment::getAssessmentSeq))
                .toList();
    }

    /** 그 버전의 가장 최근 위험 평가. 없으면 null */
    public RiskAssessment getLatestRisk(long versionId) {
        List<RiskAssessment> risks = getRisks(versionId);
        return risks.isEmpty() ? null : risks.get(risks.size() - 1);
    }

    public RiskAssessment getRisk(long versionId, int assessmentSeq) {
        List<RiskAssessment> found = impl.getByCondition(RiskAssessment.class,
                Map.of("version_id", versionId, "assessment_seq", assessmentSeq));
        return found.isEmpty() ? null : found.get(0);
    }

    // ── 검토 요청 ──

    /** 그 버전의 검토 요청(오래된 것부터, 취소된 것 포함) */
    public List<ReviewRequest> getRequests(long versionId) {
        return sortedRequests(getByCondition(Map.of("version_id", versionId)));
    }

    /** 그 버전의 가장 최근 검토 요청. 없으면 null */
    public ReviewRequest getLatestRequest(long versionId) {
        List<ReviewRequest> requests = getRequests(versionId);
        return requests.isEmpty() ? null : requests.get(requests.size() - 1);
    }

    /** 그 사람이 검토자인 요청(오래된 것부터) */
    public List<ReviewRequest> getRequestsByReviewer(long reviewerId) {
        return sortedRequests(getByCondition(Map.of("reviewer_id", reviewerId)));
    }

    // ── 과제 · 답변 · 평가 ──

    public Challenge saveChallenge(Challenge challenge) {
        return impl.save(challenge);
    }

    /** 그 요청의 과제(배정 순서 = 번호 순) */
    public List<Challenge> getChallenges(long requestId) {
        return impl.getByCondition(Challenge.class, Map.of("request_id", requestId)).stream()
                .sorted(Comparator.comparingLong(Challenge::getChallengeId))
                .toList();
    }

    public Challenge getChallenge(long challengeId) {
        return impl.getById(Challenge.class, challengeId);
    }

    public ChallengeResponse saveResponse(ChallengeResponse response) {
        return impl.save(response);
    }

    /** 그 과제의 답변. 없으면 null(과제마다 하나, challenge_id UNIQUE) */
    public ChallengeResponse getResponse(long challengeId) {
        List<ChallengeResponse> found = impl.getByCondition(ChallengeResponse.class, Map.of("challenge_id", challengeId));
        return found.isEmpty() ? null : found.get(0);
    }

    public Evaluation saveEvaluation(Evaluation evaluation) {
        return impl.save(evaluation);
    }

    /** 그 답변의 평가. 없으면 null */
    public Evaluation getEvaluation(long responseId) {
        return impl.getById(Evaluation.class, responseId);
    }

    /** 그 답변의 평가를 지운다(임시 저장한 점수를 다시 비웠을 때) */
    public void deleteEvaluation(long responseId) {
        impl.delete(Evaluation.class, Map.of("response_id", responseId));
    }

    // ── 검토 회차 · 체크리스트 · 판정 ──

    public Review saveReview(Review review) {
        return impl.save(review);
    }

    /** 그 요청의 검토 회차. 없으면 null(요청마다 하나, request_id UNIQUE) */
    public Review getReview(long requestId) {
        List<Review> found = impl.getByCondition(Review.class, Map.of("request_id", requestId));
        return found.isEmpty() ? null : found.get(0);
    }

    public Review getReviewById(long reviewId) {
        return impl.getById(Review.class, reviewId);
    }

    public ChecklistItem saveChecklistItem(ChecklistItem item) {
        return impl.save(item);
    }

    /** 체크리스트 항목(번호 순) */
    public List<ChecklistItem> getChecklistItems() {
        return impl.getByCondition(ChecklistItem.class, Map.of()).stream()
                .sorted(Comparator.comparingLong(ChecklistItem::getItemId))
                .toList();
    }

    public ReviewCheck saveCheck(ReviewCheck check) {
        return impl.save(check);
    }

    /** 그 검토 회차의 체크 결과(항목 번호 순) */
    public List<ReviewCheck> getChecks(long reviewId) {
        return impl.getByCondition(ReviewCheck.class, Map.of("review_id", reviewId)).stream()
                .sorted(Comparator.comparingLong(ReviewCheck::getItemId))
                .toList();
    }

    public Feedback saveFeedback(Feedback feedback) {
        return impl.save(feedback);
    }

    /** 그 검토 회차의 판정. 결정 전이면 null */
    public Feedback getFeedback(long reviewId) {
        return impl.getById(Feedback.class, reviewId);
    }

    public FeedbackItem saveFeedbackItem(FeedbackItem item) {
        return impl.save(item);
    }

    /** 그 검토 회차의 보완 요청 항목(번호 순) */
    public List<FeedbackItem> getFeedbackItems(long reviewId) {
        return impl.getByCondition(FeedbackItem.class, Map.of("review_id", reviewId)).stream()
                .sorted(Comparator.comparingLong(FeedbackItem::getFeedbackItemId))
                .toList();
    }

    private static List<ReviewRequest> sortedRequests(List<ReviewRequest> requests) {
        return requests.stream().sorted(Comparator.comparingLong(ReviewRequest::getRequestId)).toList();
    }
}
