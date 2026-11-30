package have.persistence;

import static have.persistence.RepositoryStorageContract.assertInsertRoundTrip;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import have.approval.Approval;
import have.approval.ApprovalCase;
import have.approval.OutboxEvent;
import have.approval.Revocation;
import have.audit.AuditEvent;
import have.audit.Notification;
import have.auth.User;
import have.auth.WorkMember;
import have.certificate.Certificate;
import have.certificate.ShareLink;
import have.common.HashTool;
import have.common.code.ActorType;
import have.common.code.AuditAction;
import have.common.code.ChallengeKind;
import have.common.code.ConfidenceLevel;
import have.common.code.ContributionStage;
import have.common.code.DecisionState;
import have.common.code.DeliveryState;
import have.common.code.EvidenceType;
import have.common.code.MemberRole;
import have.common.code.NotificationType;
import have.common.code.RequestState;
import have.common.code.ReviewDecision;
import have.common.code.ReviewState;
import have.common.code.RevisionState;
import have.common.code.SigningState;
import have.common.code.WorkStatus;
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
import have.work.model.AiDisclosure;
import have.work.model.AiToolUsage;
import have.work.model.Contribution;
import have.work.model.EvidenceItem;
import have.work.model.FeedbackResponse;
import have.work.model.Revision;
import have.work.model.RevisionDraftFile;
import have.work.model.VersionEvidence;
import have.work.model.Work;
import have.work.model.WorkVersion;

/**
 * 저장 공통 검사의 보기 데이터 (2단계 묶음 9, D12). 테이블마다 한 행씩 외래 키 순서대로 넣어 보고, 다시 읽은 값이 같은지 본다.
 * stub(AllMappingsStorageTest)과 jdbc(JdbcPersistencePostgresTest)가 같은 데이터를 쓴다. 시드 사용자 1(작성자) · 2(검토자) · 4(최종 승인자)가 있어야 한다.
 */
final class StorageSamples {

    /** PostgreSQL TIMESTAMP의 정밀도(마이크로초) */
    private static final Instant AT = Instant.parse("2026-11-30T05:14:02.123456Z");
    private static final LocalDate DATE = LocalDate.of(2026, 12, 2);
    private static final String HASH = HashTool.getTextSha256("보기");

    private final IPersistence persistence;
    private final List<TableMapping<?>> mappings;
    private final Set<Class<?>> checked = new HashSet<>();

    private StorageSamples(IPersistence persistence, List<TableMapping<?>> mappings) {
        this.persistence = persistence;
        this.mappings = mappings;
    }

    /** 모든 대응을 확인하고, 확인한 엔티티의 종류를 돌려준다 */
    static Set<Class<?>> assertAll(IPersistence persistence, List<TableMapping<?>> mappings) {
        StorageSamples samples = new StorageSamples(persistence, mappings);
        samples.assertWork();
        return samples.checked;
    }

    @SuppressWarnings("unchecked")
    private <T> TableMapping<T> getMapping(Class<T> type) {
        return (TableMapping<T>) mappings.stream().filter(m -> m.getType() == type).findFirst()
                .orElseThrow(() -> new AssertionError("저장 대응이 없습니다: " + type.getSimpleName()));
    }

    @SuppressWarnings("unchecked")
    private <T> T add(T entity) {
        Class<T> type = (Class<T>) entity.getClass();
        checked.add(type);
        return assertInsertRoundTrip(persistence, getMapping(type), entity);
    }

    /** 이미 있는 사용자: 시드의 행을 읽어 조건 조회와 같은지 본다 */
    private void assertUser(long userId) {
        checked.add(User.class);
        User user = persistence.getById(User.class, userId);
        TableMapping<User> mapping = getMapping(User.class);
        List<User> found = persistence.getByCondition(User.class, Map.of("email", user.getEmail()));
        assertEquals(1, found.size());
        assertEquals(mapping.getColumns(user), mapping.getColumns(found.get(0)));
    }

    private void assertWork() {
        long author = 1L;
        long reviewer = 2L;
        long approver = 4L;
        assertUser(author);
        long workId = add(new Work(null, author, "저장 검사 · 한글 제목", "{\"noAiUsed\":false,\"tools\":[]}")).getWorkId();
        add(new WorkMember(workId, reviewer, MemberRole.REVIEWER));
        long versionId = add(new WorkVersion(null, workId, 1, HASH, "w1/v1/보고서.pdf", WorkStatus.DRAFT, null, AT, 0)).getVersionId();
        long nextId = add(new WorkVersion(null, workId, 2, HashTool.getTextSha256("v2"), "w1/v2/보고서.pdf", WorkStatus.SUBMITTED, "변경 사유", AT, 3)).getVersionId();
        add(new AiDisclosure(versionId, "초안 작성", false));
        add(new AiToolUsage(versionId, 1, "ChatGPT", "ChatGPT", "초안 작성, 교정·번역", ""));
        add(new Contribution(versionId, 1, ContributionStage.DRAFT, ActorType.MIXED, "초안", AT));
        long evidenceId = add(new EvidenceItem(null, EvidenceType.WEB_SOURCE, "문서", "https://example.com/a", null)).getEvidenceId();
        add(new EvidenceItem(null, EvidenceType.SUPPORT_FILE, "실험", "w1/v1/evidence/x/a.csv", HASH));
        add(new VersionEvidence(versionId, evidenceId));
        assertReview(workId, versionId, nextId, reviewer, approver);
        add(new AuditEvent(null, workId, 1, author, AuditAction.REQUEST_REVIEW, "사유", AT, HashTool.ZERO_HASH, HASH));
        add(new AuditEvent(null, workId, null, null, AuditAction.VERIFY, null, AT, HASH, HashTool.getTextSha256("다음")));
        add(new Notification(null, reviewer, versionId, NotificationType.REVIEW_REQUESTED, AT, null));
        add(new Notification(null, reviewer, versionId, NotificationType.RESUBMITTED, AT, AT));
    }

    private void assertReview(long workId, long versionId, long nextId, long reviewer, long approver) {
        String policy = "GP-T-" + UUID.randomUUID().toString().substring(0, 8);
        add(new GatePolicy(policy, 4, 7));
        add(new RiskAssessment(versionId, 1, policy, 2, 2, 1, 0, "근거"));
        long requestId = add(new ReviewRequest(null, versionId, 1, reviewer, RequestState.REQUESTED, null, DATE, AT)).getRequestId();
        long challengeId = add(new Challenge(null, requestId, ChallengeKind.TEACH_BACK, "설명해 주세요.", "채점 기준")).getChallengeId();
        long responseId = add(new ChallengeResponse(null, challengeId, "답변", ConfidenceLevel.HIGH, AT)).getResponseId();
        long draftChallengeId = add(new Challenge(null, requestId, ChallengeKind.WHAT_IF, "바꿔 보세요.", "기준")).getChallengeId();
        add(new ChallengeResponse(null, draftChallengeId, "", null, null));
        add(new Evaluation(responseId, 2, "정확해요.", false));
        long reviewId = add(new Review(null, requestId, ReviewState.COMPLETED, "메모", HASH)).getReviewId();
        long itemId = add(new ChecklistItem(null, "저장 검사 항목", false)).getItemId();
        add(new ReviewCheck(reviewId, itemId, true));
        add(new Feedback(reviewId, "2/2점 · 치명 오류 없음", "메모", ReviewDecision.REVISION_REQUIRED));
        long feedbackItemId = add(new FeedbackItem(null, reviewId, "3장 2절", "출처 표기가 빠졌어요.")).getFeedbackItemId();
        long revisionId = add(new Revision(null, versionId, reviewId, null, nextId, RevisionState.SUBMITTED, DATE, "변경 요약", "")).getRevisionId();
        add(new RevisionDraftFile(revisionId, 1, "w1/draft/a.pdf"));
        add(new FeedbackResponse(feedbackItemId, true, "더했어요.", AT));
        assertApproval(versionId, reviewId, approver);
    }

    private void assertApproval(long versionId, long reviewId, long approver) {
        long caseId = add(new ApprovalCase(null, reviewId, versionId, DecisionState.APPROVED, null, AT, UUID.randomUUID().toString())).getCaseId();
        long approvalId = add(new Approval(null, caseId, approver, AT)).getApprovalId();
        add(new Revocation(null, approvalId, approver, "철회 사유", AT, UUID.randomUUID().toString()));
        long certificateId = add(new Certificate(null, approvalId, "{\"n\":1,\"title\":\"제목\"}", SigningState.PENDING, null, null, null)).getCertificateId();
        add(new OutboxEvent(null, certificateId, DeliveryState.PENDING, 0));
        add(new ShareLink(null, certificateId, HashTool.getTextSha256(UUID.randomUUID().toString()), AT, null));
    }
}
