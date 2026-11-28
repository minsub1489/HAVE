package have.review.service;

import static have.review.ReviewFixture.APPROVER;
import static have.review.ReviewFixture.AUTHOR;
import static have.review.ReviewFixture.CLOCK;
import static have.review.ReviewFixture.OTHER_REVIEWER;
import static have.review.ReviewFixture.REVIEWER;
import static have.review.ReviewFixture.TODAY;
import static have.review.ReviewFixture.WORK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import have.audit.AuditPayload;
import have.common.ApiException;
import have.common.code.AuditAction;
import have.common.code.ConfidenceLevel;
import have.common.code.RequestState;
import have.common.code.ReviewDecision;
import have.common.code.ReviewState;
import have.common.code.RiskLevel;
import have.common.code.WorkStatus;
import have.review.ConfirmedResult;
import have.review.ReviewFixture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

/** 검토 시작(B7) · 해시 불일치 중지(B16) · 검토 통과와 IReviewResult(B8), docs/api.md 5.8 · 5.9 · 5.11의 확인. */
class ReviewServiceTest {

    private static final String ANSWER = "버전 ID는 승인 대상을 식별하고, SHA-256은 파일 바이트가 같은지 비교해요.";
    private static final String MEMO = "근거와 답변이 결과물 내용과 맞아요.";

    private ReviewFixture f;
    private ReviewRequestService requestService;
    private ReviewService service;
    private long requestId;
    private List<Long> challengeIds;

    @BeforeEach
    void setUp() {
        f = new ReviewFixture();
        f.putVersion(21L, 1, WorkStatus.SUBMITTED);
        requestService = new ReviewRequestService(f.works, f.authorization, f.reviews, f.query, CLOCK);
        service = new ReviewService(f.works, f.auditLog, f.reviews, f.query);
        // 보통 위험(5점) → 과제 2개, 4점 중 3점
        new RiskService(f.works, f.auditLog, f.reviews, f.query).assessRisk(21L, new RiskForm(2, 2, 1, 0, "근거"));
        requestId = requestService.requestReview(21L, new ReviewRequestForm(REVIEWER, APPROVER, null, TODAY)).getRequestId();
        List<ChallengeInfo> challenges = requestService.getChallenges(requestId);
        challengeIds = challenges.stream().map(ChallengeInfo::getChallengeId).toList();
        requestService.submitAnswers(requestId, new AnswerForm(
                challengeIds.stream().map(id -> new AnswerForm.Answer(id, ANSWER, ConfidenceLevel.HIGH)).toList()));
        f.setLogin(REVIEWER);
    }

    private ReviewForm passForm() {
        return form(List.of(2, 1), false, true, MEMO);
    }

    private ReviewForm form(List<Integer> scores, boolean critical, boolean allChecked, String memo) {
        List<ReviewForm.EvaluationInput> evaluations = new ArrayList<>();
        for (int i = 0; i < scores.size(); i++) {
            evaluations.add(new ReviewForm.EvaluationInput(challengeIds.get(i), scores.get(i), "근거가 결과물과 맞아요.", critical && i == 0));
        }
        List<ReviewForm.CheckInput> checks = new ArrayList<>();
        for (long item = 1; item <= 4; item++) {
            checks.add(new ReviewForm.CheckInput(item, allChecked || item < 4));
        }
        return new ReviewForm(evaluations, checks, memo);
    }

    // ── B7 내게 온 검토 요청 · 검토 시작 ──

    @Test
    void 내게_온_요청을_제목_작성자_등급과_함께_돌려준다() {
        List<AssignedRequest> rows = service.getAssignedRequests(null);
        assertEquals(1, rows.size());
        AssignedRequest row = rows.get(0);
        assertEquals(requestId, row.getRequestId());
        assertEquals("HAVE 설계 보고서", row.getTitle());
        assertEquals(WorkStatus.REVIEW_PENDING, row.getStatus());
        assertEquals(RequestState.REQUESTED, row.getState());
        assertEquals(AUTHOR, row.getAuthor().getUserId());
        assertEquals("사용자1", row.getAuthor().getName());
        assertEquals(RiskLevel.MEDIUM, row.getLevel());

        assertEquals(List.of(), service.getAssignedRequests(Set.of(RequestState.CLOSED)));
        f.setLogin(OTHER_REVIEWER);
        assertEquals(List.of(), service.getAssignedRequests(null));
    }

    @Test
    void 해시가_같으면_검토를_시작하고_IN_REVIEW가_된다() {
        StartReviewResult result = service.startReview(requestId);
        assertFalse(result.isHalted());
        assertNull(result.getMessage());
        assertEquals(RequestState.IN_REVIEW, result.getRequest().getState());
        assertEquals(ReviewState.IN_PROGRESS, result.getRequest().getReview().getState());
        assertEquals(4, result.getRequest().getReview().getChecks().size());
        assertNull(result.getRequest().getReview().getFeedback());
        assertEquals(WorkStatus.IN_REVIEW, f.getStatus(21L));
        verify(f.works).setWorkStatus(WORK, WorkStatus.IN_REVIEW);
    }

    @Test
    void 해시가_다르면_시작하지_않고_중지를_기록한다() {
        f.setFileTampered(21L);
        StartReviewResult result = service.startReview(requestId);
        assertTrue(result.isHalted());
        assertEquals("등록된 파일의 해시가 등록 당시 값과 달라요.", result.getMessage());
        assertEquals(ReviewState.HALTED, result.getRequest().getReview().getState());
        assertEquals(RequestState.REQUESTED, result.getRequest().getState());
        assertEquals(WorkStatus.REVIEW_PENDING, f.getStatus(21L), "상태는 바뀌지 않는다");
        verify(f.works, never()).setWorkStatus(WORK, WorkStatus.IN_REVIEW);

        ArgumentCaptor<AuditPayload> payload = ArgumentCaptor.forClass(AuditPayload.class);
        verify(f.auditLog).record(eq(WORK), eq(REVIEWER), eq(AuditAction.HALT_REVIEW), payload.capture());
        assertEquals("파일 해시 불일치", payload.getValue().getReason());
    }

    @Test
    void 지정_검토자가_아니면_403이다() {
        f.setLogin(OTHER_REVIEWER);
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class, () -> service.startReview(requestId)).getStatus());
        f.setLogin(AUTHOR);
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class, () -> service.startReview(requestId)).getStatus());
    }

    @Test
    void 답변_전이거나_이미_시작했으면_409다() {
        service.startReview(requestId);
        ApiException e = assertThrows(ApiException.class, () -> service.startReview(requestId));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
        assertEquals("검토를 시작할 수 있는 상태가 아니에요.", e.getMessage());
    }

    // ── B8 검토 통과 ──

    @Test
    void 통과하면_판정과_해시를_남기고_APPROVAL_PENDING이_된다() {
        service.startReview(requestId);
        ReviewRequestInfo info = service.submitReview(requestId, passForm());

        assertEquals(RequestState.CLOSED, info.getState());
        ReviewRequestInfo.ReviewInfo review = info.getReview();
        assertEquals(ReviewState.COMPLETED, review.getState());
        assertEquals(MEMO, review.getMemo());
        assertEquals(64, review.getReviewDigest().length());
        assertTrue(review.getChecks().stream().allMatch(ReviewRequestInfo.CheckInfo::isChecked));
        assertEquals(ReviewDecision.PASS, review.getFeedback().getDecision());
        assertEquals("3/4점 · 치명 오류 없음", review.getFeedback().getEvaluationSummary());
        assertEquals(MEMO, review.getFeedback().getComment());
        assertEquals(List.of(), review.getFeedback().getItems());
        assertEquals(WorkStatus.APPROVAL_PENDING, f.getStatus(21L));
        verify(f.works).setWorkStatus(WORK, WorkStatus.APPROVAL_PENDING);

        f.setLogin(AUTHOR);
        List<ChallengeInfo> challenges = requestService.getChallenges(requestId);
        assertEquals(2, challenges.get(0).getEvaluation().getScore(), "검토가 끝나면 작성자도 평가를 본다");
        assertNull(challenges.get(0).getRubric());
    }

    @Test
    void 같은_내용이면_해시가_같고_메모가_다르면_해시가_다르다() {
        service.startReview(requestId);
        String digest = service.submitReview(requestId, passForm()).getReview().getReviewDigest();
        String again = service.getReviewDigest(f.works.getReviewTarget(21L), f.reviews.getChallenges(requestId),
                f.reviews.getChallenges(requestId).stream()
                        .map(c -> f.reviews.getEvaluation(f.reviews.getResponse(c.getChallengeId()).getResponseId())).toList(),
                f.reviews.getChecklistItems(), java.util.Map.of(1L, true, 2L, true, 3L, true, 4L, true), MEMO, ReviewDecision.PASS);
        assertEquals(digest, again);
        String other = service.getReviewDigest(f.works.getReviewTarget(21L), f.reviews.getChallenges(requestId),
                f.reviews.getChallenges(requestId).stream()
                        .map(c -> f.reviews.getEvaluation(f.reviews.getResponse(c.getChallengeId()).getResponseId())).toList(),
                f.reviews.getChecklistItems(), java.util.Map.of(1L, true, 2L, true, 3L, true, 4L, true), "다른 메모", ReviewDecision.PASS);
        assertFalse(digest.equals(other));
    }

    @Test
    void 점수가_모자라면_400이고_사유를_모두_담는다() {
        service.startReview(requestId);
        ApiException e = assertThrows(ApiException.class, () -> service.submitReview(requestId, form(List.of(1, 1), false, false, " ")));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("통과하려면 4점 중 3점 이상이어야 해요 (위험 보통).", e.getMessage());
        assertEquals("체크리스트 4항목을 모두 확인해 주세요.", e.getFields().get("checks"));
        assertEquals("검토 메모를 2,000자 이내로 적어 주세요.", e.getFields().get("memo"));
        assertEquals(WorkStatus.IN_REVIEW, f.getStatus(21L));
        assertNull(f.reviews.getFeedback(f.reviews.getReview(requestId).getReviewId()), "거절되면 아무것도 저장하지 않는다");
    }

    @Test
    void 치명_오류가_있거나_평가가_빠지면_통과할_수_없다() {
        service.startReview(requestId);
        ApiException critical = assertThrows(ApiException.class, () -> service.submitReview(requestId, form(List.of(2, 2), true, true, MEMO)));
        assertEquals("치명 오류가 있는 답변이 있으면 통과할 수 없어요. 수정을 요청해 주세요.", critical.getFields().get("critical"));

        ApiException missing = assertThrows(ApiException.class, () -> service.submitReview(requestId, form(List.of(2), false, true, MEMO)));
        assertEquals("모든 답변에 점수(0~2)와 근거를 입력해 주세요.", missing.getFields().get("evaluations"));

        ApiException outOfRange = assertThrows(ApiException.class, () -> service.submitReview(requestId, form(List.of(3, 1), false, true, MEMO)));
        assertNotNull(outOfRange.getFields().get("evaluations"));
    }

    @Test
    void 검토를_시작하지_않았으면_409이고_검토자가_아니면_403이다() {
        ApiException e = assertThrows(ApiException.class, () -> service.submitReview(requestId, passForm()));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
        assertEquals("검토를 시작한 버전만 결정할 수 있어요.", e.getMessage());
        service.startReview(requestId);
        f.setLogin(APPROVER);
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class, () -> service.submitReview(requestId, passForm())).getStatus());
    }

    // ── IReviewResult (04가 부름) ──

    @Test
    void 통과한_버전은_확정_결과가_있고_isPassed가_참이다() {
        assertNull(service.getConfirmedResult(21L));
        assertFalse(service.isPassed(21L));
        service.startReview(requestId);
        assertNull(service.getConfirmedResult(21L), "진행 중인 검토는 확정 결과가 아니다");

        String digest = service.submitReview(requestId, passForm()).getReview().getReviewDigest();
        ConfirmedResult result = service.getConfirmedResult(21L);
        assertEquals(requestId, result.getRequestId());
        assertEquals(21L, result.getVersionId());
        assertEquals(REVIEWER, result.getReviewerId());
        assertEquals(ReviewDecision.PASS, result.getDecision());
        assertEquals(digest, result.getReviewDigest());
        assertTrue(service.isPassed(21L));
        assertFalse(service.isPassed(99L));
    }

    @Test
    void 저장된_평가가_기준에_못_미치면_isPassed가_거짓이다() {
        service.startReview(requestId);
        service.submitReview(requestId, passForm());
        long responseId = f.reviews.getResponse(challengeIds.get(1)).getResponseId();
        f.reviews.saveEvaluation(new have.review.model.Evaluation(responseId, 0, "고친 값", false));
        assertFalse(service.isPassed(21L));
    }
}
