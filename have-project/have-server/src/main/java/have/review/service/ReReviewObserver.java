package have.review.service;

import java.time.Clock;
import java.time.Instant;

import have.common.code.RequestState;
import have.common.code.WorkStatus;
import have.persistence.review.ReviewRepository;
import have.review.model.Challenge;
import have.review.model.ChallengeResponse;
import have.review.model.ReviewRequest;
import have.review.model.RiskAssessment;
import have.work.status.StatusChange;
import have.work.status.WorkStatusObserver;
import have.work.status.WorkStatusSubject;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 옵서버 패턴의 네 번째 ConcreteObserver (디자인 패턴 문서 7장, UC05, B14). 재제출로 새 버전이 생기면 재검토를 연결한다.
 * 직전 버전의 위험 평가 · 검토 요청 · 과제를 새 버전에 사본으로 만든다. 검토자는 그대로이고(작업마다 한 명), 평가 점수는 복사하지 않는다.
 * 새 상태가 REVIEW_PENDING(근거 그대로)이면 답변도 제출된 상태로 복사하고, CHALLENGE_PENDING(근거 변경)이면 답변을 비워 둔다
 * (이전 답변은 과제 조회의 reference로 보여 줌). 이력 · 알림 옵서버와 실행 순서에 기대지 않는다(2단계 결정 6).
 */
@Component
public class ReReviewObserver implements WorkStatusObserver {

    private final ReviewRepository reviews;
    private final Clock clock;

    @Autowired
    public ReReviewObserver(ReviewRepository reviews) {
        this(reviews, Clock.systemUTC());
    }

    /** 시각을 고정해 테스트할 때 쓴다 */
    ReReviewObserver(ReviewRepository reviews, Clock clock) {
        this.reviews = reviews;
        this.clock = clock;
    }

    @Override
    public void update(WorkStatusSubject subject) {
        StatusChange change = subject.getState();
        if (!change.isNewVersion() || !change.isResubmission()) {
            return;
        }
        ReviewRequest base = reviews.getLatestRequest(change.getPreviousVersionId());
        RiskAssessment risk = base == null ? null : reviews.getLatestRisk(change.getPreviousVersionId());
        if (risk == null) {
            throw new IllegalStateException("재제출한 버전의 직전 검토 요청이나 위험 평가가 없습니다: 버전 " + change.getPreviousVersionId());
        }
        long versionId = change.getVersionId();
        RiskAssessment copied = reviews.saveRisk(new RiskAssessment(versionId, 1, risk.getPolicyVersion(), risk.getAiUsageScore(),
                risk.getImportanceScore(), risk.getEvidenceGapScore(), risk.getPastFailureScore(), risk.getRationale()));
        ReviewRequest request = reviews.save(new ReviewRequest(null, versionId, copied.getAssessmentSeq(), base.getReviewerId(),
                RequestState.REQUESTED, base.getMessage(), base.getDueDate(), Instant.now(clock)));
        for (Challenge challenge : reviews.getChallenges(base.getRequestId())) {
            Challenge next = reviews.saveChallenge(new Challenge(null, request.getRequestId(), challenge.getKind(), challenge.getPrompt(),
                    challenge.getRubric()));
            ChallengeResponse response = reviews.getResponse(challenge.getChallengeId());
            if (change.getTo() == WorkStatus.REVIEW_PENDING && response != null) {
                reviews.saveResponse(new ChallengeResponse(null, next.getChallengeId(), response.getAnswer(), response.getConfidence(),
                        response.getSubmittedAt()));
            }
        }
    }
}
