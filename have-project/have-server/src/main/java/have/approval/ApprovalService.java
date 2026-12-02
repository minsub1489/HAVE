package have.approval;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import have.approval.ApprovalCaseResponse.ApprovalView;
import have.approval.ApprovalCaseResponse.Condition;
import have.approval.ApprovalCaseResponse.RevocationView;
import have.approval.ApprovalCaseResponse.UserRef;
import have.audit.AuditPayload;
import have.audit.IAuditLog;
import have.audit.INotification;
import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.auth.User;
import have.certificate.Certificate;
import have.certificate.CertificatePayload;
import have.common.ApiException;
import have.common.code.ApprovalEffect;
import have.common.code.AuditAction;
import have.common.code.NotificationType;
import have.common.code.DecisionState;
import have.common.code.MemberRole;
import have.common.code.ReviewDecision;
import have.common.code.SigningState;
import have.common.code.WorkStatus;
import have.persistence.approval.ApprovalRepository;
import have.persistence.approval.CertificateRepository;
import have.review.ConfirmedResult;
import have.review.IReviewResult;
import have.work.IWorkVersion;
import have.work.ReviewTarget;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 최종 승인 · 반려 · 철회 (04 Approval · IApprovalAPI · IApprovalStatus, UC06 · UC10). 담당 C. */
@Service
public class ApprovalService implements IApprovalStatus {

    private final ApprovalRepository approvals;
    private final CertificateRepository certificates;
    private final IWorkVersion work;
    private final IReviewResult reviews;
    private final IAuthorization authorization;
    private final IAuditLog audit;
    private final INotification notifications;

    public ApprovalService(ApprovalRepository approvals, CertificateRepository certificates,
            IWorkVersion work, IReviewResult reviews, IAuthorization authorization,
            IAuditLog audit, INotification notifications) {
        this.approvals = approvals;
        this.certificates = certificates;
        this.work = work;
        this.reviews = reviews;
        this.authorization = authorization;
        this.audit = audit;
        this.notifications = notifications;
    }

    /**
     * UC06 — 승인 대기 중인 버전의 승인 건을 조회하거나 없으면 생성한다.
     *
     * @param versionId 결과물 버전 ID
     * @return 승인 조건과 승인 상태를 담은 승인 건 응답
     */
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public ApprovalCaseResponse getApprovalCase(long versionId) {
        User user = authorization.getCurrentUser();
        ReviewTarget target = work.getReviewTarget(versionId);
        requireAuthorization(user, target, AuthAction.VIEW);

        ApprovalCase approvalCase = approvals.getByVersion(versionId);
        ConfirmedResult review = reviews.getConfirmedResult(versionId);
        if (approvalCase == null) {
            if (target.getStatus() != WorkStatus.APPROVAL_PENDING || !isPassingReview(target, review)) {
                throw ApiException.notFound("승인 건을 찾을 수 없어요.");
            }
            approvalCase = approvals.save(new ApprovalCase(null, review.getReviewId(), versionId,
                    DecisionState.PENDING, null, null, null));
        }
        return getResponse(approvalCase, target, review, user);
    }

    /**
     * UC06 — 5대 승인 조건과 낙관적 잠금·멱등 키를 검증한 뒤 최종 승인하고 증명서 발급을 대기열에 등록한다.
     *
     * @param caseId 승인 건 ID
     * @param key 멱등 요청 UUID 문자열
     * @param expectedRevision 클라이언트가 확인한 버전 잠금 번호
     * @return 승인 결정과 발급 대기 증명서 ID가 포함된 응답
     */
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public ApprovalCaseResponse approve(long caseId, String key, int expectedRevision) {
        String decisionKey = requireKey(key);
        User actor = authorization.getCurrentUser();
        ApprovalCase approvalCase = requireCase(caseId);
        ReviewTarget target = work.getReviewTarget(approvalCase.getVersionId());
        ConfirmedResult review = reviews.getConfirmedResult(target.getVersionId());
        requireAuthorization(actor, target, AuthAction.APPROVE);
        if (!isDesignatedApprover(target, review, actor)) {
            throw ApiException.forbidden("지정 최종 승인자만 승인할 수 있어요. 작성자와 검토자는 승인할 수 없어요.");
        }

        if (approvalCase.getState() == DecisionState.APPROVED && Objects.equals(decisionKey, approvalCase.getDecisionKey())) {
            return getResponse(approvalCase, target, review, actor);
        }
        if (approvalCase.getState() != DecisionState.PENDING || approvals.getByDecisionKey(decisionKey) != null) {
            throw ApiException.conflict("이미 최종 결정이 있거나 사용한 승인 요청 키예요.");
        }
        if (target.getRevision() != expectedRevision) {
            throw ApiException.conflict("다른 창에서 이 버전이 바뀌었어요. 다시 열어 주세요.");
        }
        requireConditions(getConditions(approvalCase, target, review, actor));

        User reviewer = authorization.getMembers(target.getWorkId(), MemberRole.REVIEWER).stream()
                .filter(member -> member.getUserId() == review.getReviewerId())
                .findFirst().orElseThrow(() -> ApiException.conflict("검토 결과의 검토자를 확인할 수 없어요."));
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Approval approval = approvals.saveApproval(new Approval(null, caseId, actor.getUserId(), now));
        Certificate certificate = certificates.save(new Certificate(null, approval.getApprovalId(),
                "{}", SigningState.PENDING, null, null, null));
        CertificatePayload payload = new CertificatePayload(certificate.getCertificateId(), target.getWorkId(),
                target.getTitle(), target.getVersionId(), target.getVersionNo(), target.getFileName(), target.getFileHash(),
                UserRef.from(actor), now, UserRef.from(reviewer), review.getReviewDigest());
        certificates.save(new Certificate(certificate.getCertificateId(), approval.getApprovalId(),
                payload.getCanonical(), SigningState.PENDING, null, null, null));
        ApprovalCase decided = approvals.save(new ApprovalCase(caseId, approvalCase.getReviewId(),
                approvalCase.getVersionId(), DecisionState.APPROVED, null, now, decisionKey));

        // A의 상태 변경이 같은 트랜잭션에서 D의 이력·알림 및 C의 발급 요청 옵서버를 부른다.
        work.setWorkStatus(target.getWorkId(), WorkStatus.APPROVED);
        return getResponse(decided, work.getReviewTarget(target.getVersionId()), review, actor);
    }

    /**
     * UC06 — 승인 건을 반려하고 같은 트랜잭션에서 수정 회차를 연다.
     *
     * @param caseId 승인 건 ID
     * @param key 멱등 요청 UUID 문자열
     * @param expectedRevision 클라이언트가 확인한 버전 잠금 번호
     * @param reason 반려 사유 (1~2,000자)
     * @return 반려 결정이 반영된 승인 건 응답
     */
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public ApprovalCaseResponse reject(long caseId, String key, int expectedRevision, String reason) {
        String decisionKey = requireKey(key);
        User actor = authorization.getCurrentUser();
        ApprovalCase approvalCase = requireCase(caseId);
        ReviewTarget target = work.getReviewTarget(approvalCase.getVersionId());
        ConfirmedResult review = reviews.getConfirmedResult(target.getVersionId());
        requireAuthorization(actor, target, AuthAction.REJECT);
        if (!isDesignatedApprover(target, review, actor)) {
            throw ApiException.forbidden("지정 최종 승인자만 반려할 수 있어요. 작성자와 검토자는 반려할 수 없어요.");
        }
        if (approvalCase.getState() == DecisionState.REJECTED && Objects.equals(decisionKey, approvalCase.getDecisionKey())) {
            return getResponse(approvalCase, target, review, actor);
        }
        if (approvalCase.getState() != DecisionState.PENDING || approvals.getByDecisionKey(decisionKey) != null
                || target.getStatus() != WorkStatus.APPROVAL_PENDING
                || target.getVersionNo() != target.getLatestVersionNo()) {
            throw ApiException.conflict("반려할 수 있는 상태가 아니에요.");
        }
        if (target.getRevision() != expectedRevision) {
            throw ApiException.conflict("다른 창에서 이 버전이 바뀌었어요. 다시 열어 주세요.");
        }
        String rejection = requireReason(reason, "반려");
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        ApprovalCase decided = approvals.save(new ApprovalCase(caseId, approvalCase.getReviewId(),
                target.getVersionId(), DecisionState.REJECTED, rejection, now, decisionKey));
        work.createRevision(target.getVersionId(), null, caseId, null);
        work.setWorkStatus(target.getWorkId(), WorkStatus.REVISION_REQUIRED, rejection);
        return getResponse(decided, work.getReviewTarget(target.getVersionId()), review, actor);
    }

    /**
     * UC10 — 승인 기록은 보존하고 철회와 감사 이벤트를 추가한다.
     *
     * @param approvalId 승인 기록 ID
     * @param key 멱등 요청 UUID 문자열
     * @param reason 철회 사유 (1~2,000자)
     * @return 철회 정보가 포함된 승인 상태 응답
     */
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public ApprovalView revoke(long approvalId, String key, String reason) {
        String requestKey = requireKey(key);
        User actor = authorization.getCurrentUser();
        Approval approval = requireApproval(approvalId);
        ReviewTarget target = getApprovedTarget(approvalId);
        if (actor.getUserId() != approval.getApproverId()
                || !authorization.isAuthorized(actor.getUserId(), target.getWorkId(), AuthAction.REVOKE)) {
            throw ApiException.forbidden("이 버전을 승인한 최종 승인자만 철회할 수 있어요.");
        }
        Revocation existing = getRevocation(approvalId);
        if (existing != null) {
            if (!Objects.equals(requestKey, existing.getRequestKey())) {
                throw ApiException.conflict("이미 철회한 승인이에요.");
            }
            return getApprovalView(approval, existing);
        }
        if (approvals.getRevocationByKey(requestKey) != null) {
            throw ApiException.conflict("이미 사용한 철회 요청 키예요.");
        }
        String revocationReason = requireReason(reason, "철회");
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Revocation revocation = approvals.saveRevocation(new Revocation(null, approvalId, actor.getUserId(),
                revocationReason, now, requestKey));
        audit.record(target.getWorkId(), actor.getUserId(), AuditAction.REVOKE,
                AuditPayload.of(target.getVersionNo(), revocationReason));
        Certificate certificate = certificates.getByApproval(approvalId);
        CertificatePayload payload = CertificatePayload.parse(certificate.getImmutablePayload());
        notifications.notify(target.getAuthorId(), NotificationType.APPROVAL_REVOKED, target.getVersionId());
        if (payload.getReviewer().getUserId() != target.getAuthorId()) {
            notifications.notify(payload.getReviewer().getUserId(), NotificationType.APPROVAL_REVOKED, target.getVersionId());
        }
        return getApprovalView(approval, revocation, certificate);
    }

    private static String requireKey(String key) {
        if (key == null || key.isBlank()) {
            throw ApiException.badRequest("Idempotency-Key 헤더에 UUID를 넣어 주세요.");
        }
        return key;
    }

    private static String requireReason(String reason, String action) {
        if (reason == null || reason.isBlank() || reason.strip().length() > 2000) {
            throw ApiException.badRequest(action + " 사유를 2,000자 이내로 입력해 주세요.");
        }
        return reason.strip();
    }

    /**
     * 증명서 발급에 필요한 승인 기록과 검토 다이제스트 요약을 조회한다.
     *
     * @param approvalId 승인 기록 ID
     * @return 승인 요약 정보
     */
    @Override
    public ApprovalResult getApprovalResult(long approvalId) {
        Approval approval = requireApproval(approvalId);
        ApprovalCase approvalCase = requireCase(approval.getCaseId());
        ReviewTarget target = work.getReviewTarget(approvalCase.getVersionId());
        ConfirmedResult review = reviews.getConfirmedResult(target.getVersionId());
        if (review == null || review.getReviewId() != approvalCase.getReviewId()
                || review.getVersionId() != target.getVersionId()) {
            throw new IllegalStateException("승인의 근거가 된 검토 결과가 없습니다.");
        }
        return new ApprovalResult(approvalId, approvalCase.getCaseId(), target.getWorkId(), target.getVersionId(),
                target.getVersionNo(), approval.getApproverId(), approval.getApprovedAt(), target.getFileHash(),
                review.getReviewDigest());
    }

    /**
     * 승인 효력(유효/철회)과 작업의 최신 버전 번호를 조회한다.
     *
     * @param approvalId 승인 기록 ID
     * @return 현재 승인 효력과 버전 비교 정보
     */
    @Override
    public ApprovalValidity getCurrentValidity(long approvalId) {
        Approval approval = approvals.getApproval(approvalId);
        if (approval == null) {
            return new ApprovalValidity(ApprovalEffect.NONE, 0, 0);
        }
        ReviewTarget target = getApprovedTarget(approvalId);
        ApprovalEffect effect = getRevocation(approvalId) == null ? ApprovalEffect.VALID : ApprovalEffect.REVOKED;
        return new ApprovalValidity(effect, target.getVersionNo(), target.getLatestVersionNo());
    }

    /**
     * 승인 기록에 연결된 결과물 버전 대상을 조회한다.
     *
     * @param approvalId 승인 기록 ID
     * @return 승인된 버전의 검토 대상 정보
     */
    public ReviewTarget getApprovedTarget(long approvalId) {
        ApprovalCase approvalCase = requireCase(requireApproval(approvalId).getCaseId());
        return work.getReviewTarget(approvalCase.getVersionId());
    }

    /**
     * 승인의 철회 기록을 조회한다.
     *
     * @param approvalId 승인 기록 ID
     * @return 철회 기록, 철회되지 않았으면 {@code null}
     */
    public Revocation getRevocation(long approvalId) {
        return approvals.getRevocation(approvalId);
    }

    /**
     * 증명서 발급 대기 중인 승인 ID 목록을 오름차순으로 조회한다.
     *
     * @return 발급 대기 승인 ID 목록
     */
    @Override
    public List<Long> getPendingIssues() {
        return approvals.getPendingIssues().stream()
                .map(OutboxEvent::getCertificateId)
                .map(certificates::getById)
                .map(Certificate::getApprovalId)
                .sorted()
                .toList();
    }

    private ApprovalCase requireCase(long caseId) {
        ApprovalCase approvalCase = approvals.getById(caseId);
        if (approvalCase == null) {
            throw ApiException.notFound("승인 건을 찾을 수 없어요.");
        }
        return approvalCase;
    }

    private Approval requireApproval(long approvalId) {
        Approval approval = approvals.getApproval(approvalId);
        if (approval == null) {
            throw ApiException.notFound("승인 기록을 찾을 수 없어요.");
        }
        return approval;
    }

    private ApprovalCaseResponse getResponse(ApprovalCase approvalCase, ReviewTarget target,
            ConfirmedResult review, User user) {
        boolean pending = approvalCase.getState() == DecisionState.PENDING;
        List<Condition> conditions = pending ? getConditions(approvalCase, target, review, user) : List.of();
        ApprovalView approvalView = null;
        Long certificateId = null;
        if (approvalCase.getState() == DecisionState.APPROVED) {
            Approval approval = approvals.getApprovalByCase(approvalCase.getCaseId());
            Certificate certificate = certificates.getByApproval(approval.getApprovalId());
            certificateId = certificate.getCertificateId();
            approvalView = getApprovalView(approval, getRevocation(approval.getApprovalId()), certificate);
        }
        return new ApprovalCaseResponse(approvalCase.getCaseId(), target.getWorkId(), target.getVersionId(),
                target.getVersionNo(), approvalCase.getReviewId(), approvalCase.getState(),
                approvalCase.getRejectionReason(), approvalCase.getDecidedAt(), target.getRevision(),
                conditions, approvalView, certificateId);
    }

    private ApprovalView getApprovalView(Approval approval, Revocation revocation) {
        return getApprovalView(approval, revocation, certificates.getByApproval(approval.getApprovalId()));
    }

    private ApprovalView getApprovalView(Approval approval, Revocation revocation, Certificate certificate) {
        CertificatePayload payload = CertificatePayload.parse(certificate.getImmutablePayload());
        RevocationView revocationView = revocation == null ? null : new RevocationView(
                revocation.getRevocationId(), payload.getApprover(), revocation.getReason(), revocation.getRevokedAt());
        return new ApprovalView(approval.getApprovalId(), payload.getApprover(), approval.getApprovedAt(),
                revocation == null ? ApprovalEffect.VALID : ApprovalEffect.REVOKED, revocationView);
    }

    private List<Condition> getConditions(ApprovalCase approvalCase, ReviewTarget target,
            ConfirmedResult review, User user) {
        boolean passed = isPassingReview(target, review);
        boolean sameVersion = target.getVersionId() == approvalCase.getVersionId()
                && target.getLatestVersionNo() == target.getVersionNo()
                && target.getStatus() == WorkStatus.APPROVAL_PENDING
                && review != null && review.getVersionId() == target.getVersionId()
                && review.getReviewId() == approvalCase.getReviewId();
        return List.of(
                new Condition("actor", isDesignatedApprover(target, review, user),
                        "지정 최종 승인자이고 작성자·검토자가 아님"),
                new Condition("review", passed, getReviewLabel(review, passed)),
                new Condition("revision", sameVersion, "검토한 버전과 승인 대상 버전이 같음 (최신 버전 · 잠금 번호 일치)"),
                new Condition("file", target.getFileHash() != null
                        && target.getFileHash().equals(target.getCurrentFileHash()), "파일 해시가 등록 당시 값과 일치"),
                new Condition("single", approvalCase.getState() == DecisionState.PENDING
                        && approvals.getApprovalByCase(approvalCase.getCaseId()) == null, "이 버전에 기존 최종 결정이 없음"));
    }

    private static String getReviewLabel(ConfirmedResult review, boolean passed) {
        String result = passed ? "검토 통과" : "검토 통과 기준 미충족";
        return review == null || review.getSummary() == null ? result : result + " · " + review.getSummary();
    }

    private boolean isPassingReview(ReviewTarget target, ConfirmedResult review) {
        return review != null && review.getVersionId() == target.getVersionId()
                && review.getDecision() == ReviewDecision.PASS && reviews.isPassed(target.getVersionId());
    }

    private boolean isDesignatedApprover(ReviewTarget target, ConfirmedResult review, User user) {
        long userId = user.getUserId();
        return userId != target.getAuthorId() && (review == null || userId != review.getReviewerId())
                && authorization.getMembers(target.getWorkId(), MemberRole.APPROVER).stream()
                        .anyMatch(member -> member.getUserId() == userId);
    }

    private void requireAuthorization(User user, ReviewTarget target, AuthAction action) {
        if (!authorization.isAuthorized(user.getUserId(), target.getWorkId(), action)) {
            throw ApiException.forbidden("이 작업에서 이 행동을 할 권한이 없어요.");
        }
    }

    private static void requireConditions(List<Condition> conditions) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (Condition condition : conditions) {
            if (!condition.isOk()) {
                fields.put(condition.getKey(), condition.getLabel());
            }
        }
        if (!fields.isEmpty()) {
            throw ApiException.badRequest("승인 조건을 충족하지 않아요: " + String.join(", ", fields.values()), fields);
        }
    }
}
