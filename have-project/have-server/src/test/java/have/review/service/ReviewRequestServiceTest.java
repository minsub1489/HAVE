package have.review.service;

import static have.review.ReviewFixture.APPROVER;
import static have.review.ReviewFixture.AUTHOR;
import static have.review.ReviewFixture.CLOCK;
import static have.review.ReviewFixture.NOW;
import static have.review.ReviewFixture.OTHER_APPROVER;
import static have.review.ReviewFixture.OTHER_REVIEWER;
import static have.review.ReviewFixture.REVIEWER;
import static have.review.ReviewFixture.TODAY;
import static have.review.ReviewFixture.WORK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;

import have.auth.IAuthorization;
import have.auth.User;
import have.common.ApiException;
import have.common.code.ChallengeKind;
import have.common.code.ConfidenceLevel;
import have.common.code.MemberRole;
import have.common.code.RequestState;
import have.common.code.WorkStatus;
import have.review.ReviewFixture;
import have.review.model.ReviewRequest;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;

/** 검토 요청(B5)과 이해 확인(B6), docs/api.md 5.2 · 5.3 · 5.5 · 5.7의 확인. */
class ReviewRequestServiceTest {

    private static final String ANSWER = "버전 ID는 승인 대상을 식별하고, SHA-256은 파일 바이트가 같은지 비교해요.";

    private ReviewFixture f;
    private RiskService riskService;
    private ReviewRequestService service;

    @BeforeEach
    void setUp() {
        f = new ReviewFixture();
        f.putVersion(21L, 1, WorkStatus.SUBMITTED);
        riskService = new RiskService(f.works, f.auditLog, f.reviews, f.query);
        service = new ReviewRequestService(f.works, f.authorization, f.reviews, f.query, CLOCK);
    }

    private void assessMedium() {
        riskService.assessRisk(21L, new RiskForm(2, 2, 1, 0, "근거"));
    }

    private ReviewRequestForm form(long reviewerId, long approverId) {
        return new ReviewRequestForm(reviewerId, approverId, " 3장 근거를 중심으로 봐 주세요. ", TODAY.plusDays(2));
    }

    private ReviewRequestInfo request() {
        assessMedium();
        return service.requestReview(21L, form(REVIEWER, APPROVER));
    }

    private AnswerForm answers(List<ChallengeInfo> challenges, String text, ConfidenceLevel confidence) {
        return new AnswerForm(challenges.stream().map(c -> new AnswerForm.Answer(c.getChallengeId(), text, confidence)).toList());
    }

    // ── B5 검토 요청 ──

    @Test
    void 검토를_요청하면_지정과_과제_배정_뒤_CHALLENGE_PENDING이_된다() {
        ReviewRequestInfo info = request();
        assertEquals(RequestState.REQUESTED, info.getState());
        assertEquals(WORK, info.getWorkId());
        assertEquals(1, info.getVersionNo());
        assertEquals(REVIEWER, info.getReviewer().getUserId());
        assertEquals("사용자2", info.getReviewer().getName());
        assertEquals(APPROVER, info.getApprover().getUserId());
        assertEquals("3장 근거를 중심으로 봐 주세요.", info.getMessage());
        assertEquals(TODAY.plusDays(2), info.getDueDate());
        assertEquals(NOW, info.getRequestedAt());
        assertEquals("MediumRiskGate", info.getRisk().getGate().getStrategy());
        assertNull(info.getReview());
        assertEquals(WorkStatus.CHALLENGE_PENDING, f.getStatus(21L));

        assertEquals(List.of(ChallengeKind.TEACH_BACK, ChallengeKind.WHAT_IF),
                f.reviews.getChallenges(info.getRequestId()).stream().map(c -> c.getKind()).toList());
        assertEquals(List.of(REVIEWER), f.authorization.getMembers(WORK, MemberRole.REVIEWER).stream().map(User::getUserId).toList());
        assertEquals(List.of(APPROVER), f.authorization.getMembers(WORK, MemberRole.APPROVER).stream().map(User::getUserId).toList());
    }

    @Test
    void 지정_과제_배정_상태_변경_순서로_부른다() {
        IAuthorization authorization = mock(IAuthorization.class);
        org.mockito.Mockito.when(authorization.getCurrentUser()).thenReturn(new User(AUTHOR, "작성자", "a@have.test", "h"));
        org.mockito.Mockito.when(authorization.isAuthorized(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.any())).thenReturn(true);
        ReviewQuery query = new ReviewQuery(authorization, f.reviews);
        assessMedium();
        new ReviewRequestService(f.works, authorization, f.reviews, query, CLOCK).requestReview(21L, form(REVIEWER, APPROVER));

        InOrder order = inOrder(authorization, f.works);
        order.verify(authorization).addMember(WORK, REVIEWER, MemberRole.REVIEWER);
        order.verify(authorization).addMember(WORK, APPROVER, MemberRole.APPROVER);
        order.verify(f.works).setWorkStatus(WORK, WorkStatus.CHALLENGE_PENDING);
    }

    @Test
    void 위험_분석이_없으면_400이다() {
        ApiException e = assertThrows(ApiException.class, () -> service.requestReview(21L, form(REVIEWER, APPROVER)));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("위험 분석을 먼저 해 주세요.", e.getMessage());
    }

    @Test
    void 제출_완료_상태가_아니면_409다() {
        assessMedium();
        f.putVersion(21L, 1, WorkStatus.REVIEW_PENDING);
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> service.requestReview(21L, form(REVIEWER, APPROVER))).getStatus());
    }

    @Test
    void 진행_중인_요청이_있으면_409다() {
        request();
        f.putVersion(21L, 1, WorkStatus.SUBMITTED);
        ApiException e = assertThrows(ApiException.class, () -> service.requestReview(21L, form(REVIEWER, APPROVER)));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
        assertEquals("이미 진행 중인 검토 요청이 있어요.", e.getMessage());
    }

    @Test
    void 검토자와_승인자가_작성자이거나_서로_같으면_400이고_칸별로_알린다() {
        assessMedium();
        ApiException self = assertThrows(ApiException.class, () -> service.requestReview(21L, form(AUTHOR, AUTHOR)));
        assertEquals(HttpStatus.BAD_REQUEST, self.getStatus());
        assertEquals("작성자 본인은 검토자가 될 수 없어요.", self.getFields().get("reviewerId"));
        assertEquals("최종 승인자는 작성자 · 검토자와 다른 사람이어야 해요.", self.getFields().get("approverId"));

        ApiException same = assertThrows(ApiException.class, () -> service.requestReview(21L, form(REVIEWER, REVIEWER)));
        assertEquals(null, same.getFields().get("reviewerId"));
        assertNotNull(same.getFields().get("approverId"));

        ApiException missing = assertThrows(ApiException.class,
                () -> service.requestReview(21L, new ReviewRequestForm(null, null, null, TODAY)));
        assertEquals("검토자 한 명을 선택해 주세요.", missing.getMessage());
        assertEquals("최종 승인자 한 명을 선택해 주세요.", missing.getFields().get("approverId"));
        verify(f.works, never()).setWorkStatus(WORK, WorkStatus.CHALLENGE_PENDING);
    }

    @Test
    void 기한은_오늘까지_되고_어제면_400이다() {
        assessMedium();
        ApiException e = assertThrows(ApiException.class,
                () -> service.requestReview(21L, new ReviewRequestForm(REVIEWER, APPROVER, null, TODAY.minusDays(1))));
        assertEquals("검토 기한은 오늘 이후 날짜로 선택해 주세요.", e.getFields().get("dueDate"));
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class,
                () -> service.requestReview(21L, new ReviewRequestForm(REVIEWER, APPROVER, "가".repeat(1001), TODAY))).getStatus());
        ReviewRequestInfo info = service.requestReview(21L, new ReviewRequestForm(REVIEWER, APPROVER, "", TODAY));
        assertNull(info.getMessage(), "빈 메시지는 null로 저장");
    }

    @Test
    void 작성자가_아니면_403이다() {
        assessMedium();
        f.setLogin(REVIEWER);
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class,
                () -> service.requestReview(21L, form(OTHER_REVIEWER, APPROVER))).getStatus());
    }

    @Test
    void v1을_취소한_뒤_다시_요청하면_검토자와_승인자를_바꿀_수_있다() {
        ReviewRequestInfo first = request();
        ReviewRequest canceled = f.reviews.getById(first.getRequestId());
        canceled.setState(RequestState.CANCELED);
        f.reviews.save(canceled);
        f.putVersion(21L, 1, WorkStatus.SUBMITTED);

        ReviewRequestInfo second = service.requestReview(21L, form(OTHER_REVIEWER, OTHER_APPROVER));
        assertEquals(OTHER_REVIEWER, second.getReviewer().getUserId());
        assertEquals(OTHER_APPROVER, second.getApprover().getUserId());
        assertTrue(f.authorization.getMemberRole(WORK, REVIEWER).isEmpty(), "이전 검토자는 구성원에서 빠진다");
        assertTrue(f.authorization.getMemberRole(WORK, APPROVER).isEmpty());
    }

    @Test
    void v2부터는_다른_검토자를_고르면_409다() {
        request();
        f.putVersion(22L, 2, WorkStatus.SUBMITTED);
        riskService.assessRisk(22L, new RiskForm(0, 0, 0, 0, "근거"));

        ApiException e = assertThrows(ApiException.class, () -> service.requestReview(22L, form(OTHER_REVIEWER, APPROVER)));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
        assertEquals("이 작업의 검토자와 최종 승인자는 바꿀 수 없어요. 처음 지정한 사람에게 요청해 주세요.", e.getMessage());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class,
                () -> service.requestReview(22L, form(REVIEWER, OTHER_APPROVER))).getStatus());

        ReviewRequestInfo same = service.requestReview(22L, form(REVIEWER, APPROVER));
        assertEquals(2, same.getVersionNo());
        assertEquals("LowRiskGate", same.getRisk().getGate().getStrategy());
    }

    @Test
    void 버전의_검토_요청은_가장_최근_것이고_없으면_404다() {
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.getReviewRequest(21L)).getStatus());
        ReviewRequestInfo info = request();
        assertEquals(info.getRequestId(), service.getReviewRequest(21L).getRequestId());
        f.setLogin(5L);
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class, () -> service.getReviewRequest(21L)).getStatus());
    }

    // ── B6 이해 확인 ──

    @Test
    void 과제의_채점_기준은_검토자에게만_보인다() {
        ReviewRequestInfo info = request();
        List<ChallengeInfo> forAuthor = service.getChallenges(info.getRequestId());
        assertEquals(2, forAuthor.size());
        assertTrue(forAuthor.stream().allMatch(c -> c.getRubric() == null && c.getResponse() == null && c.getEvaluation() == null));
        assertEquals("이 결과물의 핵심 주장과 근거를, 결과물을 보지 않은 팀원에게 설명하듯 적어 주세요.", forAuthor.get(0).getPrompt());

        f.setLogin(REVIEWER);
        assertTrue(service.getChallenges(info.getRequestId()).stream().allMatch(c -> c.getRubric() != null));

        f.setLogin(APPROVER);
        assertTrue(service.getChallenges(info.getRequestId()).stream().allMatch(c -> c.getRubric() == null));
        f.setLogin(5L);
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class, () -> service.getChallenges(info.getRequestId())).getStatus());
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ApiException.class, () -> service.getChallenges(999L)).getStatus());
    }

    @Test
    void 답변을_제출하면_REVIEW_PENDING이_되고_제출_시각이_남는다() {
        ReviewRequestInfo info = request();
        List<ChallengeInfo> challenges = service.getChallenges(info.getRequestId());
        ReviewRequestInfo after = service.submitAnswers(info.getRequestId(), answers(challenges, "  " + ANSWER + "  ", ConfidenceLevel.HIGH));
        assertEquals(RequestState.REQUESTED, after.getState());
        assertEquals(WorkStatus.REVIEW_PENDING, f.getStatus(21L));
        verify(f.works).setWorkStatus(WORK, WorkStatus.REVIEW_PENDING);

        ChallengeInfo first = service.getChallenges(info.getRequestId()).get(0);
        assertEquals(ANSWER, first.getResponse().getAnswer());
        assertEquals(ConfidenceLevel.HIGH, first.getResponse().getConfidence());
        assertEquals(NOW, first.getResponse().getSubmittedAt());
    }

    @Test
    void 답변이_20자_미만이거나_확신_정도가_없으면_400이고_순서로_알린다() {
        ReviewRequestInfo info = request();
        List<ChallengeInfo> challenges = service.getChallenges(info.getRequestId());
        AnswerForm form = new AnswerForm(List.of(
                new AnswerForm.Answer(challenges.get(0).getChallengeId(), "짧아요", ConfidenceLevel.LOW),
                new AnswerForm.Answer(challenges.get(1).getChallengeId(), ANSWER, null)));
        ApiException e = assertThrows(ApiException.class, () -> service.submitAnswers(info.getRequestId(), form));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatus());
        assertEquals("1번 답변을 20자 이상 입력해 주세요.", e.getMessage());
        assertEquals("2번 답변의 확신 정도를 선택해 주세요.", e.getFields().get("answers[1]"));
        assertEquals(WorkStatus.CHALLENGE_PENDING, f.getStatus(21L));

        AnswerForm missing = new AnswerForm(List.of(new AnswerForm.Answer(challenges.get(0).getChallengeId(), ANSWER, ConfidenceLevel.LOW)));
        assertEquals("2번 답변을 20자 이상 입력해 주세요.",
                assertThrows(ApiException.class, () -> service.submitAnswers(info.getRequestId(), missing)).getMessage());
    }

    @Test
    void 이미_제출했으면_409이고_작성자가_아니면_403이다() {
        ReviewRequestInfo info = request();
        AnswerForm form = answers(service.getChallenges(info.getRequestId()), ANSWER, ConfidenceLevel.MEDIUM);
        service.submitAnswers(info.getRequestId(), form);
        ApiException e = assertThrows(ApiException.class, () -> service.submitAnswers(info.getRequestId(), form));
        assertEquals(HttpStatus.CONFLICT, e.getStatus());
        assertEquals("이미 제출한 답변은 수정할 수 없어요. 검토 결과를 기다려 주세요.", e.getMessage());

        f.setLogin(REVIEWER);
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ApiException.class, () -> service.submitAnswers(info.getRequestId(), form)).getStatus());
    }
}
