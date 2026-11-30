package have.review.service;

import static have.review.ReviewFixture.APPROVER;
import static have.review.ReviewFixture.AUTHOR;
import static have.review.ReviewFixture.CLOCK;
import static have.review.ReviewFixture.NOW;
import static have.review.ReviewFixture.REVIEWER;
import static have.review.ReviewFixture.TODAY;
import static have.review.ReviewFixture.WORK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import have.common.code.ConfidenceLevel;
import have.common.code.RequestState;
import have.common.code.WorkStatus;
import have.review.ReviewFixture;
import have.review.model.ReviewRequest;
import have.work.status.StatusChange;
import have.work.status.WorkStatusSubject;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** B14: 재제출로 생긴 버전의 재검토 연결(ReReviewObserver)과 과제 조회의 reference (UC05, 묶음 5). */
class ReReviewObserverTest {

    private static final String ANSWER = "버전 ID는 승인 대상을 식별하고, SHA-256은 파일 바이트가 같은지 비교해요.";

    private ReviewFixture f;
    private ReviewRequestService requestService;
    private ReReviewObserver observer;
    private long baseRequestId;

    @BeforeEach
    void setUp() {
        f = new ReviewFixture();
        f.putVersion(21L, 1, WorkStatus.SUBMITTED);
        requestService = new ReviewRequestService(f.works, f.authorization, f.reviews, f.query, CLOCK);
        ReviewService reviewService = new ReviewService(f.works, f.auditLog, f.reviews, f.query, CLOCK);
        observer = new ReReviewObserver(f.reviews, CLOCK);
        new RiskService(f.works, f.auditLog, f.reviews, f.query).assessRisk(21L, new RiskForm(2, 2, 1, 0, "근거"));
        baseRequestId = requestService.requestReview(21L, new ReviewRequestForm(REVIEWER, APPROVER, "봐 주세요.", TODAY)).getRequestId();
        List<ChallengeInfo> challenges = requestService.getChallenges(baseRequestId);
        requestService.submitAnswers(baseRequestId, new AnswerForm(challenges.stream()
                .map(c -> new AnswerForm.Answer(c.getChallengeId(), ANSWER + c.getKind(), ConfidenceLevel.HIGH)).toList()));
        f.setLogin(REVIEWER);
        reviewService.startReview(baseRequestId);
        reviewService.requestRevision(baseRequestId, new RevisionForm(
                challenges.stream().map(c -> new ReviewForm.EvaluationInput(c.getChallengeId(), 1, "부족", false)).toList(), List.of(), "보완",
                List.of(new RevisionForm.FeedbackInput("3장", "출처")), TODAY));
        f.putVersion(22L, 2, WorkStatus.DRAFT);
        when(f.works.getBaseVersionId(22L)).thenReturn(21L);
        f.setLogin(AUTHOR);
    }

    private void notifyChange(WorkStatus to, boolean newVersion, boolean resubmission) {
        f.putVersion(22L, 2, to);
        WorkStatusSubject subject = mock(WorkStatusSubject.class);
        when(subject.getState()).thenReturn(new StatusChange(WORK, 22L, 2, newVersion ? null : WorkStatus.CHALLENGE_PENDING, to, AUTHOR, newVersion,
                newVersion ? 21L : null, resubmission, AUTHOR, REVIEWER, APPROVER, null));
        observer.update(subject);
    }

    @Test
    void 근거가_그대로면_위험_평가_요청_과제_답변을_복사하고_평가는_복사하지_않는다() {
        notifyChange(WorkStatus.REVIEW_PENDING, true, true);
        ReviewRequest request = f.reviews.getLatestRequest(22L);
        assertNotEquals(baseRequestId, request.getRequestId());
        assertEquals(RequestState.REQUESTED, request.getState());
        assertEquals(REVIEWER, request.getReviewerId());
        assertEquals("봐 주세요.", request.getMessage());
        assertEquals(NOW, request.getRequestedAt());
        assertEquals(5, f.reviews.getLatestRisk(22L).getTotal());
        assertEquals(1, request.getAssessmentSeq());

        List<ChallengeInfo> challenges = requestService.getChallenges(request.getRequestId());
        assertEquals(2, challenges.size());
        for (ChallengeInfo challenge : challenges) {
            assertEquals(ANSWER + challenge.getKind(), challenge.getResponse().getAnswer());
            assertEquals(NOW, challenge.getResponse().getSubmittedAt());
            assertNull(challenge.getEvaluation(), "평가는 초기화된다");
            assertNull(challenge.getReference(), "답변이 이어졌으면 참고 답변이 없다");
        }
        f.setLogin(REVIEWER);
        assertNull(f.reviews.getReview(request.getRequestId()), "검토는 다시 시작한다");
        assertEquals(RequestState.CLOSED, f.reviews.getById(baseRequestId).getState(), "이전 요청은 그대로다");
    }

    @Test
    void 근거가_바뀌면_답변을_비우고_이전_답변을_참고로_준다() {
        notifyChange(WorkStatus.CHALLENGE_PENDING, true, true);
        ReviewRequest request = f.reviews.getLatestRequest(22L);
        List<ChallengeInfo> challenges = requestService.getChallenges(request.getRequestId());
        for (ChallengeInfo challenge : challenges) {
            assertNull(challenge.getResponse());
            assertEquals(1, challenge.getReference().getVersionNo());
            assertEquals(ANSWER + challenge.getKind(), challenge.getReference().getAnswer());
            assertEquals(ConfidenceLevel.HIGH, challenge.getReference().getConfidence());
        }
        // 새로 답한 뒤에도 참고로 남는다
        requestService.saveAnswers(request.getRequestId(), new AnswerForm(List.of(
                new AnswerForm.Answer(challenges.get(0).getChallengeId(), "새 답변", null))));
        assertEquals(ANSWER + challenges.get(0).getKind(), requestService.getChallenges(request.getRequestId()).get(0).getReference().getAnswer());
        assertTrue(requestService.getChallenges(baseRequestId).stream().allMatch(c -> c.getReference() == null), "이전 버전의 과제에는 없다");
    }

    @Test
    void 재제출로_생긴_새_버전의_통지에만_움직인다() {
        notifyChange(WorkStatus.REVIEW_PENDING, false, true);
        notifyChange(WorkStatus.SUBMITTED, true, false);
        assertNull(f.reviews.getLatestRequest(22L));
    }

    @Test
    void 직전_버전에_검토_요청이_없으면_상태_변경을_막는다() {
        WorkStatusSubject subject = mock(WorkStatusSubject.class);
        when(subject.getState()).thenReturn(new StatusChange(WORK, 22L, 2, null, WorkStatus.REVIEW_PENDING, AUTHOR, true, 99L, true, AUTHOR,
                REVIEWER, APPROVER, null));
        assertThrows(IllegalStateException.class, () -> observer.update(subject));
    }
}
