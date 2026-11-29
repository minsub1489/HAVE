package have.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import have.audit.IAuditLog;
import have.audit.INotification;
import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.auth.User;
import have.certificate.Certificate;
import have.certificate.CertificateIssueObserver;
import have.certificate.CertificateIssuer;
import have.certificate.CertificateService;
import have.certificate.CertificateSigningKeys;
import have.certificate.ShareLink;
import have.common.ApiException;
import have.common.HashTool;
import have.common.code.ApprovalEffect;
import have.common.code.AuditAction;
import have.common.code.DecisionState;
import have.common.code.DeliveryState;
import have.common.code.MemberRole;
import have.common.code.NotificationType;
import have.common.code.ReviewDecision;
import have.common.code.SigningState;
import have.common.code.WorkStatus;
import have.persistence.StubPersistence;
import have.persistence.approval.ApprovalCaseMapping;
import have.persistence.approval.ApprovalMapping;
import have.persistence.approval.ApprovalRepository;
import have.persistence.approval.CertificateMapping;
import have.persistence.approval.CertificateRepository;
import have.persistence.approval.OutboxEventMapping;
import have.persistence.approval.RevocationMapping;
import have.persistence.approval.ShareLinkMapping;
import have.review.ConfirmedResult;
import have.review.IReviewResult;
import have.verification.VerificationResult.FileVerdict;
import have.verification.VerificationResult.SignatureVerdict;
import have.verification.VerificationService;
import have.work.IWorkVersion;
import have.work.ReviewTarget;
import have.work.status.StatusChange;
import have.work.status.WorkStatusSubject;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

class ApprovalFlowTest {

    private static final long WORK_ID = 12L;
    private static final long VERSION_ID = 21L;
    private static final long AUTHOR_ID = 1L;
    private static final String KEY = "0192bf6a-7a5d-719a-bf7e-bfc1a1de7ef0";
    private static final String FILE_HASH = HashTool.getTextSha256("PDF 내용");
    private static final User REVIEWER = new User(2, "김지은", null, null);
    private static final User APPROVER = new User(4, "박서연", null, null);

    private final IWorkVersion work = mock(IWorkVersion.class);
    private final IReviewResult reviews = mock(IReviewResult.class);
    private final IAuthorization authorization = mock(IAuthorization.class);
    private final IAuditLog audit = mock(IAuditLog.class);
    private final INotification notifications = mock(INotification.class);

    @TempDir
    Path keysDirectory;

    private StubPersistence persistence;
    private ApprovalRepository approvalRepository;
    private CertificateRepository certificateRepository;
    private ApprovalService approvals;
    private CertificateService certificates;
    private CertificateSigningKeys signingKeys;

    @BeforeEach
    void setUp() {
        persistence = new StubPersistence(List.of(new ApprovalCaseMapping(), new ApprovalMapping(),
                new RevocationMapping(), new CertificateMapping(), new OutboxEventMapping(), new ShareLinkMapping()));
        approvalRepository = new ApprovalRepository(persistence);
        certificateRepository = new CertificateRepository(persistence);
        approvals = new ApprovalService(approvalRepository, certificateRepository, work, reviews, authorization);
        certificates = new CertificateService(certificateRepository, approvalRepository, approvals, authorization, audit);
        signingKeys = new CertificateSigningKeys(keysDirectory.toString());

        when(work.getReviewTarget(VERSION_ID)).thenReturn(target(WorkStatus.APPROVAL_PENDING, 1, 5, FILE_HASH));
        when(reviews.getConfirmedResult(VERSION_ID)).thenReturn(
                new ConfirmedResult(35L, 30L, VERSION_ID, REVIEWER.getUserId(), ReviewDecision.PASS,
                        HashTool.getTextSha256("검토 결과")));
        when(reviews.isPassed(VERSION_ID)).thenReturn(true);
        when(authorization.getCurrentUser()).thenReturn(APPROVER);
        when(authorization.isAuthorized(APPROVER.getUserId(), WORK_ID, AuthAction.VIEW)).thenReturn(true);
        when(authorization.isAuthorized(APPROVER.getUserId(), WORK_ID, AuthAction.APPROVE)).thenReturn(true);
        when(authorization.getMembers(WORK_ID, MemberRole.APPROVER)).thenReturn(List.of(APPROVER));
        when(authorization.getMembers(WORK_ID, MemberRole.REVIEWER)).thenReturn(List.of(REVIEWER));

        CertificateIssueObserver observer = new CertificateIssueObserver(approvalRepository, certificateRepository);
        WorkStatusSubject subject = mock(WorkStatusSubject.class);
        when(subject.getState()).thenReturn(new StatusChange(WORK_ID, VERSION_ID, 1, WorkStatus.APPROVAL_PENDING,
                WorkStatus.APPROVED, APPROVER.getUserId(), false, null, false, AUTHOR_ID, REVIEWER.getUserId(),
                APPROVER.getUserId(), null));
        doAnswer(invocation -> {
            observer.update(subject);
            when(work.getReviewTarget(VERSION_ID)).thenReturn(target(WorkStatus.APPROVED, 1, 6, FILE_HASH));
            return null;
        }).when(work).setWorkStatus(WORK_ID, WorkStatus.APPROVED);
    }

    @Test
    void 승인_조회와_재전송은_같은_레코드를_돌려준다() {
        ApprovalCaseResponse pending = approvals.getApprovalCase(VERSION_ID);
        assertThat(pending.state()).isEqualTo(DecisionState.PENDING);
        assertThat(pending.conditions()).hasSize(5).allMatch(ApprovalCaseResponse.Condition::ok);
        assertThat(approvals.getApprovalCase(VERSION_ID).caseId()).isEqualTo(pending.caseId());

        ApprovalCaseResponse approved = approvals.approve(pending.caseId(), KEY, 5);
        assertThat(approved.state()).isEqualTo(DecisionState.APPROVED);
        assertThat(approved.revision()).isEqualTo(6);
        assertThat(approved.approval().approver().name()).isEqualTo(APPROVER.getName());
        assertThat(approvals.approve(pending.caseId(), KEY, 5)).isEqualTo(approved);
        assertStatus(HttpStatus.CONFLICT, () -> approvals.approve(pending.caseId(),
                "28bb5a0a-259d-4d69-97a2-cab729af0211", 6));
        assertThat(approvals.getApprovalResult(approved.approval().approvalId()).getFileHash()).isEqualTo(FILE_HASH);
        assertThat(approvals.getPendingIssues()).containsExactly(approved.approval().approvalId());
        assertThat(certificates.getCertificate(approved.certificateId()).signingState()).isEqualTo(SigningState.PENDING);
        verify(work, times(1)).setWorkStatus(WORK_ID, WorkStatus.APPROVED);
    }

    @Test
    void 다른_잠금_번호와_바뀐_파일과_자기_승인을_차단한다() {
        long caseId = approvals.getApprovalCase(VERSION_ID).caseId();
        assertStatus(HttpStatus.CONFLICT, () -> approvals.approve(caseId, KEY, 4));

        when(work.getReviewTarget(VERSION_ID)).thenReturn(
                target(WorkStatus.APPROVAL_PENDING, 1, 5, HashTool.getTextSha256("바뀐 파일")));
        assertThatThrownBy(() -> approvals.approve(caseId, KEY, 5))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(error.getFields()).containsKey("file");
                });

        User author = new User(AUTHOR_ID, "작성자", null, null);
        when(authorization.getCurrentUser()).thenReturn(author);
        when(authorization.isAuthorized(AUTHOR_ID, WORK_ID, AuthAction.APPROVE)).thenReturn(true);
        when(authorization.getMembers(WORK_ID, MemberRole.APPROVER)).thenReturn(List.of(author));
        assertStatus(HttpStatus.FORBIDDEN, () -> approvals.approve(caseId, KEY, 5));
        assertThat(approvalRepository.getApprovalByCase(caseId)).isNull();
    }

    @Test
    void 발급과_공유_검증은_서명과_철회와_파일_판정을_분리한다() {
        ApprovalCaseResponse approved = approve();
        long approvalId = approved.approval().approvalId();
        long certId = approved.certificateId();
        CertificateIssuer issuer = issuer(signingKeys);
        issuer.issue(approvalId);
        issuer.issue(approvalId);

        assertThat(certificates.getCertificateByApproval(approvalId).signingState()).isEqualTo(SigningState.READY);
        assertThat(approvals.getPendingIssues()).isEmpty();
        verify(notifications, times(1)).notify(AUTHOR_ID, NotificationType.CERTIFICATE_ISSUED, VERSION_ID);
        var share = certificates.createShareLink(certId, null);
        ShareLink stored = certificateRepository.getLinkByTokenHash(HashTool.getTextSha256(share.token()));
        assertThat(stored.getTokenHash()).isNotEqualTo(share.token());

        // 만료·중지는 2단계 명령이다. 조회가 기존 비활성 행을 차단하는지는 여기서 보호한다.
        certificateRepository.saveLink(new ShareLink(null, certId, HashTool.getTextSha256("1".repeat(32)),
                Instant.now().minusSeconds(1), null));
        certificateRepository.saveLink(new ShareLink(null, certId, HashTool.getTextSha256("2".repeat(32)),
                null, Instant.now()));
        persistence.save(new Revocation(null, approvalId, APPROVER.getUserId(), "오류 확인", Instant.now(), KEY));
        when(work.getReviewTarget(VERSION_ID)).thenReturn(target(WorkStatus.APPROVED, 2, 6, FILE_HASH));

        // 같은 키 디렉터리로 새 인스턴스를 띄워도 이전 서명을 검증할 수 있다.
        VerificationService verification = new VerificationService(certificates, approvals,
                new CertificateSigningKeys(keysDirectory.toString()), audit);
        var checked = verification.verify(share.token(), FILE_HASH.toUpperCase(java.util.Locale.ROOT));
        assertThat(checked.signature()).isEqualTo(SignatureVerdict.PASS);
        assertThat(checked.file()).isEqualTo(FileVerdict.MATCH);
        assertThat(checked.effect()).isEqualTo(ApprovalEffect.REVOKED);
        assertThat(checked.latestVersionNo()).isEqualTo(2);
        assertThat(checked.isLatest()).isFalse();
        assertThat(checked.revocationReason()).isEqualTo("오류 확인");

        Certificate issued = certificateRepository.getById(certId);
        certificateRepository.save(new Certificate(certId, approvalId, issued.getImmutablePayload() + " ",
                issued.getSigningState(), issued.getSignature(), issued.getKeyId(), issued.getIssuedAt()));
        var changed = verification.verify(share.token(), null);
        assertThat(changed.signature()).isEqualTo(SignatureVerdict.FAIL);
        assertThat(changed.effect()).isEqualTo(ApprovalEffect.REVOKED);
        assertThat(changed.file()).isEqualTo(FileVerdict.NOT_CHECKED);
        assertThat(verification.verify(share.token(), "0".repeat(64)).file()).isEqualTo(FileVerdict.DIFFERENT);
        assertStatus(HttpStatus.NOT_FOUND, () -> verification.verify("1".repeat(32), null));
        assertStatus(HttpStatus.NOT_FOUND, () -> verification.verify("2".repeat(32), null));
        assertStatus(HttpStatus.NOT_FOUND, () -> verification.verify(null, null));
        verify(audit, times(3)).record(eq(WORK_ID), isNull(), eq(AuditAction.VERIFY), any());
    }

    @Test
    void 서명_실패는_승인_효력을_바꾸지_않고_이력을_남긴다() throws IOException {
        ApprovalCaseResponse approved = approve();
        long certId = approved.certificateId();
        Path invalidDirectory = Files.createFile(keysDirectory.resolve("cannot-create-keys-here"));
        issuer(new CertificateSigningKeys(invalidDirectory.toString())).issue(approved.approval().approvalId());

        assertThat(certificates.getCertificate(certId).signingState()).isEqualTo(SigningState.FAILED);
        assertThat(certificates.getCertificate(certId).retryCount()).isEqualTo(1);
        assertThat(approvalRepository.getIssue(certId).getDeliveryState()).isEqualTo(DeliveryState.FAILED);
        assertThat(approvals.getCurrentValidity(approved.approval().approvalId()).getEffect())
                .isEqualTo(ApprovalEffect.VALID);
        verify(audit).record(eq(WORK_ID), isNull(), eq(AuditAction.ISSUE_FAILED), any());
        assertStatus(HttpStatus.CONFLICT, () -> certificates.createShareLink(certId, null));
    }

    private ApprovalCaseResponse approve() {
        return approvals.approve(approvals.getApprovalCase(VERSION_ID).caseId(), KEY, 5);
    }

    private CertificateIssuer issuer(CertificateSigningKeys keys) {
        return new CertificateIssuer(approvals, approvalRepository, certificateRepository, keys, audit, notifications);
    }

    private static ReviewTarget target(WorkStatus status, int latest, int revision, String currentHash) {
        return new ReviewTarget(WORK_ID, VERSION_ID, 1, latest, AUTHOR_ID, "HAVE 설계 보고서", "HAVE.pdf", status,
                FILE_HASH, currentHash, revision, false);
    }

    private static void assertStatus(HttpStatus status, Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ApiException.class,
                error -> assertThat(error.getStatus()).isEqualTo(status));
    }
}
