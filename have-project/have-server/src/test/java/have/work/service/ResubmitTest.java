package have.work.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.auth.User;
import have.common.ApiException;
import have.common.HashTool;
import have.common.code.ActorType;
import have.common.code.ContributionStage;
import have.common.code.EvidenceType;
import have.common.code.RevisionState;
import have.common.code.WorkStatus;
import have.persistence.StubPersistence;
import have.persistence.work.RevisionRepository;
import have.persistence.work.WorkMappings;
import have.persistence.work.WorkRepository;
import have.review.FeedbackPoint;
import have.review.IReviewResult;
import have.work.model.AiDisclosure;
import have.work.model.AiToolUsage;
import have.work.model.Contribution;
import have.work.model.EvidenceItem;
import have.work.model.Revision;
import have.work.model.Work;
import have.work.model.WorkVersion;
import have.work.service.ResubmitRequest.Basis;
import have.work.service.ResubmitRequest.EvidenceInput;
import have.work.service.ResubmitRequest.FeedbackAnswer;
import have.work.status.StatusChange;
import have.work.status.WorkStatusSubject;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A14: 수정본 재제출(RevisionService.resubmit · isAllResolved · isBasisChanged)과 revisionRound 응답 (UC05, docs/api.md 4.7). */
class ResubmitTest {

    static final byte[] PDF = "%PDF-1.7 v1".getBytes(StandardCharsets.UTF_8);
    static final byte[] PDF2 = "%PDF-1.7 v2".getBytes(StandardCharsets.UTF_8);
    static final byte[] CSV = "a,b".getBytes(StandardCharsets.UTF_8);
    static final String WEB = "https://example.com/a";
    static final LocalDate DUE = LocalDate.of(2026, 12, 2);

    WorkRepository works;
    RevisionRepository revisions;
    MemoryFileStore fileStore;
    IAuthorization authorization;
    IReviewResult reviewResult;
    WorkStatusSubject subject;
    RevisionService service;
    List<StatusChange> changes;
    long workId;
    long v1;
    long webId;
    long fileId;

    @BeforeEach
    void setUp() {
        StubPersistence persistence = new StubPersistence(WorkMappings.getAll());
        works = new WorkRepository(persistence);
        revisions = new RevisionRepository(persistence);
        fileStore = new MemoryFileStore();
        authorization = mock(IAuthorization.class);
        when(authorization.getCurrentUser()).thenReturn(new User(1L, "김하늘", "haneul@have.test", "x"));
        when(authorization.isAuthorized(eq(1L), anyLong(), eq(AuthAction.EDIT_WORK))).thenReturn(true);
        reviewResult = mock(IReviewResult.class);
        when(reviewResult.getFeedbackItems(31L)).thenReturn(List.of(new FeedbackPoint(9L, "3장 2절", "출처"), new FeedbackPoint(10L, "5장", "수치")));
        subject = new WorkStatusSubject(works, revisions, authorization);
        changes = new ArrayList<>();
        subject.addObserver(s -> changes.add(s.getState()));
        service = getService("2026-12-01T03:00:00Z");

        workId = works.save(new Work(null, 1L, "HAVE 설계 보고서", null)).getWorkId();
        v1 = works.saveVersion(new WorkVersion(null, workId, 1, HashTool.getSha256(PDF), "w1/v1/a.pdf", WorkStatus.REVISION_REQUIRED, null,
                Instant.now(), 7)).getVersionId();
        works.saveDisclosure(new AiDisclosure(v1, "초안 작성", false), List.of(new AiToolUsage(v1, 1, "ChatGPT", "ChatGPT", "초안 작성, 교정·번역", "")));
        works.saveContribution(new Contribution(v1, 1, ContributionStage.DRAFT, ActorType.AI, "초안", Instant.parse("2026-11-30T05:00:00Z")));
        webId = works.saveEvidence(v1, new EvidenceItem(null, EvidenceType.WEB_SOURCE, "문서", WEB, null)).getEvidenceId();
        fileId = works.saveEvidence(v1, new EvidenceItem(null, EvidenceType.SUPPORT_FILE, "실험", "w1/v1/evidence/x/a.csv", HashTool.getSha256(CSV))).getEvidenceId();
        saveRound(31L, null);
    }

    RevisionService getService(String now) {
        return new RevisionService(works, revisions, fileStore, subject, authorization, reviewResult, Clock.fixed(Instant.parse(now), ZoneOffset.UTC));
    }

    void saveRound(Long reviewId, Long caseId) {
        Revision before = revisions.getByVersion(v1);
        revisions.save(new Revision(before == null ? null : before.getRevisionId(), v1, reviewId, caseId, null, RevisionState.OPEN,
                reviewId == null ? null : DUE, "", ""));
    }

    static List<FeedbackAnswer> getAnswers() {
        return List.of(new FeedbackAnswer(9L, true, " 출처를 더했어요. "), new FeedbackAnswer(10L, false, "수치는 맞아요."));
    }

    static ResubmitRequest getRequest(List<FeedbackAnswer> answers, String response, Basis basis) {
        return new ResubmitRequest(null, " 3장 2절의 출처를 보완했어요. ", response, answers, basis);
    }

    ResubmitResult resubmit(ResubmitRequest request, VersionFile... evidenceFiles) {
        return service.resubmit(1L, workId, new VersionFile("보고서.pdf", PDF2), request, List.of(evidenceFiles));
    }

    ApiException getError(ResubmitRequest request, VersionFile... evidenceFiles) {
        return assertThrows(ApiException.class, () -> resubmit(request, evidenceFiles));
    }

    DisclosureRequest getDisclosure(String scope) {
        return new DisclosureRequest(false, scope, List.of(new ToolRequest("ChatGPT", "ChatGPT", "교정·번역, 초안 작성", "")));
    }

    List<EvidenceInput> getSameEvidences() {
        return List.of(new EvidenceInput(fileId, null, null, null, null), new EvidenceInput(webId, null, null, null, null));
    }

    @Test
    void 근거를_그대로_두면_새_버전이_검토_대기가_되고_신고_근거_기여를_이어받는다() {
        ResubmitResult result = resubmit(getRequest(getAnswers(), "", null));
        assertFalse(result.isBasisChanged());
        WorkVersion v2 = works.getLatestVersion(workId);
        assertEquals(result.getVersionId(), v2.getVersionId());
        assertEquals(2, v2.getVersionNo());
        assertEquals(WorkStatus.REVIEW_PENDING, v2.getStatus());
        assertEquals(HashTool.getSha256(PDF2), v2.getFileHash());
        assertEquals("초안 작성", works.getDisclosure(v2.getVersionId()).getUsageScope());
        assertEquals("초안 작성, 교정·번역", works.getTools(v2.getVersionId()).get(0).getUsageMethod());
        assertEquals(List.of(webId, fileId), works.getEvidences(v2.getVersionId()).stream().map(EvidenceItem::getEvidenceId).toList());
        assertEquals(Instant.parse("2026-11-30T05:00:00Z"), works.getContributions(v2.getVersionId()).get(0).getCreatedAt());
        assertEquals(WorkStatus.REVISION_REQUIRED, works.getVersion(v1).getStatus(), "이전 버전은 그대로 남는다");

        Revision round = revisions.getByVersion(v1);
        assertEquals(RevisionState.SUBMITTED, round.getState());
        assertEquals(v2.getVersionId(), round.getSubmittedVersionId());
        assertEquals("3장 2절의 출처를 보완했어요.", round.getChangeNote());
        assertTrue(revisions.getFeedbackResponse(9L).isApplied());
        assertEquals("출처를 더했어요.", revisions.getFeedbackResponse(9L).getResponse());
        assertFalse(revisions.getFeedbackResponse(10L).isApplied());

        StatusChange change = changes.get(0);
        assertTrue(change.isNewVersion());
        assertTrue(change.isResubmission());
        assertEquals(v1, change.getPreviousVersionId());
        assertEquals("v1 피드백 2건 답변 · 3장 2절의 출처를 보완했어요.", change.getReason());
        assertEquals(v1, service.getBaseVersionId(v2.getVersionId()));
        assertNull(service.getBaseVersionId(v1));
    }

    @Test
    void 재제출로_생긴_버전의_이후_전이도_재제출로_알린다() {
        resubmit(getRequest(getAnswers(), "", null));
        subject.setWorkStatus(workId, WorkStatus.IN_REVIEW);
        assertTrue(changes.get(1).isResubmission());
        assertFalse(changes.get(1).isNewVersion());
    }

    @Test
    void 근거를_바꾸면_이해_확인부터_다시_하고_새_근거를_저장한다() {
        byte[] newCsv = "c,d".getBytes(StandardCharsets.UTF_8);
        Basis basis = new Basis(getDisclosure("초안 작성"), List.of(new EvidenceInput(webId, null, null, null, null),
                new EvidenceInput(null, "WEB_SOURCE", " 새 문서 ", " https://example.com/b ", null),
                new EvidenceInput(null, "SUPPORT_FILE", "보완 실험", null, HashTool.getSha256(newCsv).toUpperCase())));
        ResubmitResult result = resubmit(getRequest(getAnswers(), "", basis), new VersionFile("b.csv", newCsv));
        assertTrue(result.isBasisChanged());
        assertEquals(WorkStatus.CHALLENGE_PENDING, works.getLatestVersion(workId).getStatus());
        List<EvidenceItem> items = works.getEvidences(result.getVersionId());
        assertEquals(List.of("문서", "새 문서", "보완 실험"), items.stream().map(EvidenceItem::getTitle).toList());
        assertEquals("https://example.com/b", items.get(1).getUri());
        assertEquals(HashTool.getSha256(newCsv), items.get(2).getFileHash());
        assertEquals(2, fileStore.files.size(), "결과물과 새 근거 파일");
        assertTrue(changes.get(0).getReason().endsWith(" · 근거 변경 → 이해 확인 다시"));
        assertEquals(2, works.getEvidences(v1).size(), "이전 버전의 근거는 그대로");
    }

    @Test
    void 신고를_바꿔도_근거_변경이고_순서나_제목만_다르면_그대로다() {
        assertFalse(resubmit(getRequest(getAnswers(), "", new Basis(getDisclosure(" 초안 작성 "), List.of(
                new EvidenceInput(fileId, null, null, null, null), new EvidenceInput(null, "WEB_SOURCE", "제목만 바꿈", WEB, null))))).isBasisChanged());
    }

    @Test
    void 신고의_범위가_다르면_근거_변경이다() {
        assertTrue(resubmit(getRequest(getAnswers(), "", new Basis(getDisclosure("교정에만"), getSameEvidences()))).isBasisChanged());
    }

    @Test
    void AI_미사용으로_바꾸면_근거_변경이다() {
        ResubmitResult result = resubmit(getRequest(getAnswers(), "", new Basis(new DisclosureRequest(true, "", List.of()), getSameEvidences())));
        assertTrue(result.isBasisChanged());
        assertTrue(works.getDisclosure(result.getVersionId()).isNoAiUsed());
        assertEquals(List.of(), works.getTools(result.getVersionId()));
    }

    @Test
    void 반려로_열린_회차는_사유에_답한다() {
        saveRound(null, 41L);
        ApiException e = getError(getRequest(List.of(), " ", null));
        assertEquals(400, e.getStatus().value());
        assertEquals("반려 사유에 대한 답변을 2,000자 이내로 입력해 주세요.", e.getFields().get("response"));
        assertEquals(400, getError(getRequest(getAnswers(), "답변", null)).getStatus().value());

        resubmit(getRequest(List.of(), " 수치를 고쳤어요. ", null));
        assertEquals("수치를 고쳤어요.", revisions.getByVersion(v1).getResponse());
        assertEquals("v1 반려 사유 답변 · 3장 2절의 출처를 보완했어요.", changes.get(0).getReason());
    }

    @Test
    void 답하지_않은_항목이_있으면_400이고_아무것도_저장하지_않는다() {
        for (List<FeedbackAnswer> answers : List.of(List.<FeedbackAnswer>of(), getAnswers().subList(0, 1),
                List.of(getAnswers().get(0), new FeedbackAnswer(10L, null, "답")), List.of(getAnswers().get(0), new FeedbackAnswer(10L, true, " ")),
                List.of(getAnswers().get(0), new FeedbackAnswer(10L, true, "가".repeat(1001))))) {
            ApiException e = getError(getRequest(answers, "", null));
            assertEquals(400, e.getStatus().value());
            assertEquals("모든 피드백 항목에 반영 여부와 답변을 입력해 주세요.", e.getFields().get("responses"));
        }
        assertEquals(1, works.getVersions(workId).size());
        assertTrue(fileStore.files.isEmpty());
        assertTrue(changes.isEmpty());
    }

    @Test
    void 변경_요약과_파일을_검사한다() {
        assertEquals("변경 요약을 2,000자 이내로 입력해 주세요.", getError(new ResubmitRequest(null, " ", "", getAnswers(), null)).getMessage());
        assertEquals("파일이 전송 중에 바뀌었어요. 다시 선택해 주세요.", getError(new ResubmitRequest("0".repeat(64), "요약", "", getAnswers(), null)).getMessage());
        ApiException same = assertThrows(ApiException.class,
                () -> service.resubmit(1L, workId, new VersionFile("a.pdf", PDF), getRequest(getAnswers(), "", null), List.of()));
        assertEquals(409, same.getStatus().value());
        assertEquals("직전 버전과 같은 파일이에요. 수정한 파일을 선택해 주세요.", same.getMessage());
        assertEquals("PDF 파일만 등록할 수 있어요. 파일 형식을 확인해 주세요.", assertThrows(ApiException.class,
                () -> service.resubmit(1L, workId, new VersionFile("a.txt", PDF2), getRequest(getAnswers(), "", null), List.of())).getMessage());
        assertEquals("검토할 PDF 파일을 선택해 주세요.",
                assertThrows(ApiException.class, () -> service.resubmit(1L, workId, null, null, null)).getMessage());
    }

    @Test
    void 근거_입력을_검사한다() {
        assertEquals("AI 사용 여부를 선택해 주세요.", getError(getRequest(getAnswers(), "", new Basis(null, getSameEvidences()))).getMessage());
        assertEquals("근거자료 1의 주소는 http 또는 https로 시작해야 해요.", getError(getRequest(getAnswers(), "", new Basis(getDisclosure("초안 작성"),
                List.of(new EvidenceInput(null, "WEB_SOURCE", "문서", "ftp://a", null))))).getMessage());
        assertEquals("근거자료 2의 파일을 선택해 주세요.", getError(getRequest(getAnswers(), "", new Basis(getDisclosure("초안 작성"),
                List.of(new EvidenceInput(webId, null, null, null, null), new EvidenceInput(null, "SUPPORT_FILE", "실험", null, "0".repeat(64)))))).getMessage());
        assertEquals("근거자료 1을 직전 버전에서 찾을 수 없어요.", getError(getRequest(getAnswers(), "", new Basis(getDisclosure("초안 작성"),
                List.of(new EvidenceInput(999L, null, null, null, null))))).getMessage());
        assertEquals(1, works.getVersions(workId).size());
    }

    @Test
    void 작성자가_아니면_403_수정_요청_상태가_아니면_409_없는_작업이면_404다() {
        assertEquals(403, assertThrows(ApiException.class,
                () -> service.resubmit(2L, workId, new VersionFile("a.pdf", PDF2), getRequest(getAnswers(), "", null), List.of())).getStatus().value());
        assertEquals(404, assertThrows(ApiException.class,
                () -> service.resubmit(1L, 999L, new VersionFile("a.pdf", PDF2), getRequest(getAnswers(), "", null), List.of())).getStatus().value());
        resubmit(getRequest(getAnswers(), "", null));
        ApiException again = assertThrows(ApiException.class, () -> service.resubmit(1L, workId,
                new VersionFile("a.pdf", "%PDF-1.7 v3".getBytes(StandardCharsets.UTF_8)), getRequest(getAnswers(), "", null), List.of()));
        assertEquals(409, again.getStatus().value());
        assertEquals("수정 요청을 받은 버전만 재제출할 수 있어요.", again.getMessage());
    }

    @Test
    void 상태_변경이_실패하면_저장한_파일을_지운다() {
        subject.addObserver(s -> {
            throw new IllegalStateException("옵서버 실패");
        });
        assertThrows(IllegalStateException.class, () -> resubmit(getRequest(getAnswers(), "", null)));
        assertTrue(fileStore.files.isEmpty());
    }

    @Test
    void 긴_변경_요약은_이력_사유의_길이에_맞춘다() {
        resubmit(new ResubmitRequest(null, "가".repeat(2000), "", getAnswers(), new Basis(getDisclosure("다름"), getSameEvidences())));
        String reason = changes.get(0).getReason();
        assertEquals(2000, reason.length());
        assertTrue(reason.endsWith("… · 근거 변경 → 이해 확인 다시"));
        assertEquals(2000, revisions.getByVersion(v1).getChangeNote().length(), "수정 회차에는 그대로 남는다");
    }

    @Test
    void 수정_회차의_응답은_출처와_상태를_계산한다() {
        RevisionRoundDetail open = service.getRevisionRound(v1);
        assertEquals("REVIEW", open.getSource());
        assertEquals(RevisionState.OPEN, open.getState());
        assertEquals(DUE, open.getDueDate());
        assertEquals(RevisionState.OPEN, getService("2026-12-02T14:59:00Z").getRevisionRound(v1).getState(), "기한 당일(한국 시간)까지");
        assertEquals(RevisionState.EXPIRED, getService("2026-12-02T15:00:00Z").getRevisionRound(v1).getState());
        saveRound(null, 41L);
        assertEquals("REJECTION", service.getRevisionRound(v1).getSource());
        resubmit(getRequest(List.of(), "답변", null));
        RevisionRoundDetail submitted = getService("2027-01-01T00:00:00Z").getRevisionRound(v1);
        assertEquals(RevisionState.SUBMITTED, submitted.getState());
        assertEquals(works.getLatestVersion(workId).getVersionId(), submitted.getSubmittedVersionId());
        assertNull(service.getRevisionRound(999L));
    }
}
