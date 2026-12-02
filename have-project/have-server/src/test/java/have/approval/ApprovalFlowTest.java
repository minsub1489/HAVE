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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import have.common.ApiExceptionHandler;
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
import have.verification.VerificationController;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class ApprovalFlowTest {

    private static final long WORK_ID = 12L;
    private static final long VERSION_ID = 21L;
    private static final long AUTHOR_ID = 1L;
    private static final String KEY = "0192bf6a-7a5d-719a-bf7e-bfc1a1de7ef0";
    private static final String OTHER_KEY = "28bb5a0a-259d-4d69-97a2-cab729af0211";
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
        approvals = new ApprovalService(approvalRepository, certificateRepository, work, reviews, authorization, audit, notifications);
        certificates = new CertificateService(certificateRepository, approvalRepository, approvals, authorization, audit);
        signingKeys = new CertificateSigningKeys(keysDirectory.toString());

        when(work.getReviewTarget(VERSION_ID)).thenReturn(target(WorkStatus.APPROVAL_PENDING, 1, 5, FILE_HASH));
        when(reviews.getConfirmedResult(VERSION_ID)).thenReturn(
                new ConfirmedResult(35L, 30L, VERSION_ID, REVIEWER.getUserId(), ReviewDecision.PASS,
                        HashTool.getTextSha256("검토 결과"), "2/2점 (기준 2점) · 치명 오류 없음 · 체크리스트 4/4"));
        when(reviews.isPassed(VERSION_ID)).thenReturn(true);
        when(authorization.getCurrentUser()).thenReturn(APPROVER);
        when(authorization.isAuthorized(APPROVER.getUserId(), WORK_ID, AuthAction.VIEW)).thenReturn(true);
        when(authorization.isAuthorized(APPROVER.getUserId(), WORK_ID, AuthAction.APPROVE)).thenReturn(true);
        when(authorization.isAuthorized(APPROVER.getUserId(), WORK_ID, AuthAction.REJECT)).thenReturn(true);
        when(authorization.isAuthorized(APPROVER.getUserId(), WORK_ID, AuthAction.REVOKE)).thenReturn(true);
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
        assertThat(pending.getState()).isEqualTo(DecisionState.PENDING);
        assertThat(pending.getConditions()).hasSize(5).allMatch(ApprovalCaseResponse.Condition::isOk);
        assertThat(pending.getConditions()).filteredOn(condition -> condition.getKey().equals("review")).singleElement()
                .satisfies(condition -> assertThat(condition.getLabel()).contains("2/2점", "기준 2점", "체크리스트 4/4"));
        assertThat(approvals.getApprovalCase(VERSION_ID).getCaseId()).isEqualTo(pending.getCaseId());

        ApprovalCaseResponse approved = approvals.approve(pending.getCaseId(), KEY, 5);
        assertThat(approved.getState()).isEqualTo(DecisionState.APPROVED);
        assertThat(approved.getRevision()).isEqualTo(6);
        assertThat(approved.getApproval().getApprover().getName()).isEqualTo(APPROVER.getName());
        assertThat(approvals.approve(pending.getCaseId(), KEY, 5)).usingRecursiveComparison().isEqualTo(approved);
        assertStatus(HttpStatus.CONFLICT, () -> approvals.approve(pending.getCaseId(),
                "28bb5a0a-259d-4d69-97a2-cab729af0211", 6));
        assertThat(approvals.getApprovalResult(approved.getApproval().getApprovalId()).getFileHash()).isEqualTo(FILE_HASH);
        assertThat(approvals.getPendingIssues()).containsExactly(approved.getApproval().getApprovalId());
        assertThat(certificates.getCertificate(approved.getCertificateId()).getSigningState()).isEqualTo(SigningState.PENDING);
        verify(work, times(1)).setWorkStatus(WORK_ID, WorkStatus.APPROVED);
    }

    @Test
    void 다른_잠금_번호와_바뀐_파일과_자기_승인을_차단한다() {
        long caseId = approvals.getApprovalCase(VERSION_ID).getCaseId();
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
        long approvalId = approved.getApproval().getApprovalId();
        long certId = approved.getCertificateId();
        CertificateIssuer issuer = issuer(signingKeys);
        issuer.issue(approvalId);
        issuer.issue(approvalId);

        assertThat(certificates.getCertificateByApproval(approvalId).getSigningState()).isEqualTo(SigningState.READY);
        assertThat(approvals.getPendingIssues()).isEmpty();
        verify(notifications, times(1)).notify(AUTHOR_ID, NotificationType.CERTIFICATE_ISSUED, VERSION_ID);
        var share = certificates.createShareLink(certId, null);
        ShareLink stored = certificateRepository.getLinkByTokenHash(HashTool.getTextSha256(share.getToken()));
        assertThat(stored.getTokenHash()).isNotEqualTo(share.getToken());

        // 만료·중지는 2단계 명령이다. 조회가 기존 비활성 행을 차단하는지는 여기서 보호한다.
        certificateRepository.saveLink(new ShareLink(null, certId, HashTool.getTextSha256("1".repeat(32)),
                Instant.now().minusSeconds(1), null));
        certificateRepository.saveLink(new ShareLink(null, certId, HashTool.getTextSha256("2".repeat(32)),
                null, Instant.now()));
        var revoked = approvals.revoke(approvalId, KEY, "오류 확인");
        assertThat(revoked.getEffect()).isEqualTo(ApprovalEffect.REVOKED);
        assertThat(approvals.revoke(approvalId, KEY, "오류 확인")).usingRecursiveComparison().isEqualTo(revoked);
        assertStatus(HttpStatus.CONFLICT, () -> approvals.revoke(approvalId, OTHER_KEY, "다시 철회"));
        verify(audit, times(1)).record(eq(WORK_ID), eq(APPROVER.getUserId()), eq(AuditAction.REVOKE), any());
        verify(notifications, times(1)).notify(AUTHOR_ID, NotificationType.APPROVAL_REVOKED, VERSION_ID);
        verify(notifications, times(1)).notify(REVIEWER.getUserId(), NotificationType.APPROVAL_REVOKED, VERSION_ID);
        when(work.getReviewTarget(VERSION_ID)).thenReturn(target(WorkStatus.APPROVED, 2, 6, FILE_HASH));

        // 같은 키 디렉터리로 새 인스턴스를 띄워도 이전 서명을 검증할 수 있다.
        VerificationService verification = new VerificationService(certificates, approvals,
                new CertificateSigningKeys(keysDirectory.toString()), audit);
        var checked = verification.verify(share.getToken(), FILE_HASH.toUpperCase(java.util.Locale.ROOT));
        assertThat(checked.getSignature()).isEqualTo(SignatureVerdict.PASS);
        assertThat(checked.getFile()).isEqualTo(FileVerdict.MATCH);
        assertThat(checked.getEffect()).isEqualTo(ApprovalEffect.REVOKED);
        assertThat(checked.getLatestVersionNo()).isEqualTo(2);
        assertThat(checked.isLatest()).isFalse();
        assertThat(checked.getRevocationReason()).isEqualTo("오류 확인");

        when(work.getReviewTarget(VERSION_ID)).thenReturn(new ReviewTarget(WORK_ID, VERSION_ID, 1, 2,
                AUTHOR_ID, "HAVE 설계 보고서", "HAVE.pdf", WorkStatus.APPROVED, "0".repeat(64), "0".repeat(64), 6, false));
        assertThat(verification.verify(share.getToken(), FILE_HASH).getFile()).isEqualTo(FileVerdict.MATCH);
        when(work.getReviewTarget(VERSION_ID)).thenReturn(target(WorkStatus.APPROVED, 2, 6, FILE_HASH));

        Certificate issued = certificateRepository.getById(certId);
        certificateRepository.save(new Certificate(certId, approvalId, issued.getImmutablePayload() + " ",
                issued.getSigningState(), issued.getSignature(), issued.getKeyId(), issued.getIssuedAt()));
        var changed = verification.verify(share.getToken(), null);
        assertThat(changed.getSignature()).isEqualTo(SignatureVerdict.FAIL);
        assertThat(changed.getEffect()).isEqualTo(ApprovalEffect.REVOKED);
        assertThat(changed.getFile()).isEqualTo(FileVerdict.NOT_CHECKED);
        assertThat(verification.verify(share.getToken(), "0".repeat(64)).getFile()).isEqualTo(FileVerdict.DIFFERENT);
        assertStatus(HttpStatus.NOT_FOUND, () -> verification.verify("1".repeat(32), null));
        assertStatus(HttpStatus.NOT_FOUND, () -> verification.verify("2".repeat(32), null));
        assertStatus(HttpStatus.NOT_FOUND, () -> verification.verify(null, null));
        verify(audit, times(4)).record(eq(WORK_ID), isNull(), eq(AuditAction.VERIFY), any());
    }

    @Test
    void 공개_API에서_번호로_승인_효력과_파일_일치를_확인한다() throws Exception {
        ApprovalCaseResponse approved = approve();
        long approvalId = approved.getApproval().getApprovalId();
        issuer(signingKeys).issue(approvalId);
        String serial = certificates.getCertificate(approved.getCertificateId()).getSerial();
        var share = certificates.createShareLink(approved.getCertificateId(), null);
        approvals.revoke(approvalId, KEY, "오류 확인");
        when(work.getReviewTarget(VERSION_ID)).thenReturn(target(WorkStatus.APPROVED, 2, 6, FILE_HASH));

        var mvc = MockMvcBuilders.standaloneSetup(new VerificationController(
                new VerificationService(certificates, approvals, signingKeys, audit)))
                .setControllerAdvice(new ApiExceptionHandler()).build();
        String path = "/api/public/verifications";

        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("""
                {"serial": " %s ", "fileHash": "%s"}
                """.formatted(serial.toLowerCase(java.util.Locale.ROOT), FILE_HASH)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.serial").value(serial))
                .andExpect(jsonPath("$.signature").value("PASS"))
                .andExpect(jsonPath("$.effect").value("REVOKED"))
                .andExpect(jsonPath("$.latestVersionNo").value(2))
                .andExpect(jsonPath("$.file").value("MATCH"))
                .andExpect(jsonPath("$.title").doesNotExist())
                .andExpect(jsonPath("$.approver").doesNotExist())
                .andExpect(jsonPath("$.fileName").doesNotExist())
                .andExpect(jsonPath("$.fileHash").doesNotExist())
                .andExpect(jsonPath("$.revocationReason").doesNotExist());
        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("""
                {"token": "%s", "serial": "%s"}
                """.formatted(share.getToken(), serial)))
                .andExpect(status().isBadRequest());
        verify(audit, times(1)).record(eq(WORK_ID), isNull(), eq(AuditAction.VERIFY), any());
    }

    @Test
    void 번호_검증은_유효한_공유_링크가_있는_증명서만_찾는다() {
        ApprovalCaseResponse approved = approve();
        long certId = approved.getCertificateId();
        issuer(signingKeys).issue(approved.getApproval().getApprovalId());
        String serial = certificates.getCertificate(certId).getSerial();
        VerificationService verification = new VerificationService(certificates, approvals, signingKeys, audit);
        assertStatus(HttpStatus.NOT_FOUND, () -> verification.verifyBySerial(serial, null));

        certificateRepository.saveLink(new ShareLink(null, certId, HashTool.getTextSha256("만료"),
                Instant.now().minusSeconds(1), null));
        assertStatus(HttpStatus.NOT_FOUND, () -> verification.verifyBySerial(serial, null));
        var share = certificates.createShareLink(certId, null);
        assertThat(verification.verifyBySerial(serial, null).getFile()).isEqualTo(FileVerdict.NOT_CHECKED);

        certificates.disableShareLink(share.getLinkId());
        assertStatus(HttpStatus.NOT_FOUND, () -> verification.verifyBySerial(serial, null));
        assertStatus(HttpStatus.NOT_FOUND, () -> verification.verifyBySerial("잘못된 번호", null));
        verify(audit, times(1)).record(eq(WORK_ID), isNull(), eq(AuditAction.VERIFY), any());
    }

    @Test
    void 서명_실패는_승인_효력을_바꾸지_않고_이력을_남긴다() throws IOException {
        ApprovalCaseResponse approved = approve();
        long certId = approved.getCertificateId();
        Path invalidDirectory = Files.createFile(keysDirectory.resolve("cannot-create-keys-here"));
        issuer(new CertificateSigningKeys(invalidDirectory.toString())).issue(approved.getApproval().getApprovalId());

        assertThat(certificates.getCertificate(certId).getSigningState()).isEqualTo(SigningState.FAILED);
        assertThat(certificates.getCertificate(certId).getRetryCount()).isEqualTo(1);
        assertThat(approvalRepository.getIssue(certId).getDeliveryState()).isEqualTo(DeliveryState.FAILED);
        assertThat(approvals.getCurrentValidity(approved.getApproval().getApprovalId()).getEffect())
                .isEqualTo(ApprovalEffect.VALID);
        verify(audit).record(eq(WORK_ID), isNull(), eq(AuditAction.ISSUE_FAILED), any());
        assertStatus(HttpStatus.CONFLICT, () -> certificates.createShareLink(certId, null));
    }

    @Test
    void 반려는_수정_회차를_한_번만_열고_부적합한_입력과_권한을_거절한다() {
        long caseId = approvals.getApprovalCase(VERSION_ID).getCaseId();
        assertStatus(HttpStatus.BAD_REQUEST, () -> approvals.reject(caseId, KEY, 5, " "));
        assertStatus(HttpStatus.CONFLICT, () -> approvals.reject(caseId, KEY, 4, "오류 확인"));
        when(authorization.isAuthorized(APPROVER.getUserId(), WORK_ID, AuthAction.REJECT)).thenReturn(false);
        assertStatus(HttpStatus.FORBIDDEN, () -> approvals.reject(caseId, KEY, 5, "오류 확인"));
        when(authorization.isAuthorized(APPROVER.getUserId(), WORK_ID, AuthAction.REJECT)).thenReturn(true);
        doAnswer(invocation -> {
            when(work.getReviewTarget(VERSION_ID)).thenReturn(target(WorkStatus.REVISION_REQUIRED, 1, 6, FILE_HASH));
            return null;
        }).when(work).setWorkStatus(WORK_ID, WorkStatus.REVISION_REQUIRED, "오류 확인");

        var rejected = approvals.reject(caseId, KEY, 5, "오류 확인");
        assertThat(rejected.getState()).isEqualTo(DecisionState.REJECTED);
        assertThat(rejected.getRejectionReason()).isEqualTo("오류 확인");
        assertThat(approvals.reject(caseId, KEY, 5, "오류 확인")).usingRecursiveComparison().isEqualTo(rejected);
        assertStatus(HttpStatus.CONFLICT, () -> approvals.reject(caseId, OTHER_KEY, 6, "다시 반려"));
        verify(work, times(1)).createRevision(VERSION_ID, null, caseId, null);
        verify(work, times(1)).setWorkStatus(WORK_ID, WorkStatus.REVISION_REQUIRED, "오류 확인");
    }

    @Test
    void 발급_재시도와_링크_중지는_이미_처리한_요청을_다시_저장하지_않는다() throws IOException {
        ApprovalCaseResponse approved = approve();
        long certId = approved.getCertificateId(), approvalId = approved.getApproval().getApprovalId();
        assertStatus(HttpStatus.CONFLICT, () -> certificates.retryIssue(certId));
        Path invalidDirectory = Files.createFile(keysDirectory.resolve("cannot-create-keys-here"));
        issuer(new CertificateSigningKeys(invalidDirectory.toString())).issue(approvalId);
        assertThat(certificates.retryIssue(certId).getSigningState()).isEqualTo(SigningState.PENDING);
        assertThat(approvals.getPendingIssues()).containsExactly(approvalId);
        issuer(signingKeys).issue(approvalId);
        assertThat(certificates.getCertificate(certId).getRetryCount()).isEqualTo(1);
        assertStatus(HttpStatus.CONFLICT, () -> certificates.retryIssue(certId));

        var first = certificates.createShareLink(certId, null);
        var second = certificates.createShareLink(certId, Instant.now().plusSeconds(300));
        assertThat(certificates.disableShareLink(first.getLinkId()).getState()).isEqualTo("DISABLED");
        assertStatus(HttpStatus.CONFLICT, () -> certificates.disableShareLink(first.getLinkId()));
        assertStatus(HttpStatus.NOT_FOUND, () -> certificates.getCertificateByToken(first.getToken(), Instant.now()));
        assertThat(certificates.getCertificateByToken(second.getToken(), Instant.now()).getCertificateId()).isEqualTo(certId);
        verify(audit, times(1)).record(eq(WORK_ID), eq(APPROVER.getUserId()), eq(AuditAction.RETRY_ISSUE), any());
        verify(audit, times(1)).record(eq(WORK_ID), eq(APPROVER.getUserId()), eq(AuditAction.SHARE_LINK_DISABLED), any());
    }

    @Test
    void 승인_건은_통과한_검토가_있어야_생기고_구성원만_본다() {
        when(reviews.isPassed(VERSION_ID)).thenReturn(false);
        assertStatus(HttpStatus.NOT_FOUND, () -> approvals.getApprovalCase(VERSION_ID));
        when(reviews.isPassed(VERSION_ID)).thenReturn(true);
        when(work.getReviewTarget(VERSION_ID)).thenReturn(target(WorkStatus.IN_REVIEW, 1, 5, FILE_HASH));
        assertStatus(HttpStatus.NOT_FOUND, () -> approvals.getApprovalCase(VERSION_ID));
        when(work.getReviewTarget(VERSION_ID)).thenReturn(target(WorkStatus.APPROVAL_PENDING, 1, 5, FILE_HASH));
        when(authorization.isAuthorized(APPROVER.getUserId(), WORK_ID, AuthAction.VIEW)).thenReturn(false);
        assertStatus(HttpStatus.FORBIDDEN, () -> approvals.getApprovalCase(VERSION_ID));
    }

    @Test
    void 승인_조건은_조회한_사람과_그_사이의_변경을_반영한다() {
        long caseId = approvals.getApprovalCase(VERSION_ID).getCaseId();
        User other = new User(9L, "다른 사람", null, null);
        when(authorization.getCurrentUser()).thenReturn(other);
        when(authorization.isAuthorized(9L, WORK_ID, AuthAction.VIEW)).thenReturn(true);
        assertThat(approvals.getApprovalCase(VERSION_ID).getConditions()).filteredOn(c -> !c.isOk()).extracting(ApprovalCaseResponse.Condition::getKey)
                .containsExactly("actor");
        when(authorization.getCurrentUser()).thenReturn(APPROVER);
        when(reviews.isPassed(VERSION_ID)).thenReturn(false);
        when(work.getReviewTarget(VERSION_ID)).thenReturn(target(WorkStatus.APPROVAL_PENDING, 2, 5, HashTool.getTextSha256("바뀐 파일")));
        assertThat(approvals.getApprovalCase(VERSION_ID).getConditions()).filteredOn(c -> !c.isOk()).extracting(ApprovalCaseResponse.Condition::getKey)
                .containsExactly("review", "revision", "file");
        assertThatThrownBy(() -> approvals.approve(caseId, KEY, 5)).isInstanceOfSatisfying(ApiException.class, error -> {
            assertThat(error.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(error.getMessage()).startsWith("승인 조건을 충족하지 않아요: ");
            assertThat(error.getFields()).containsOnlyKeys("review", "revision", "file");
        });
        assertStatus(HttpStatus.NOT_FOUND, () -> approvals.approve(999L, KEY, 5));
    }

    @Test
    void 다른_서브시스템이_읽는_승인_결과와_효력() {
        assertThat(approvals.getCurrentValidity(999L).getEffect()).isEqualTo(ApprovalEffect.NONE);
        assertStatus(HttpStatus.NOT_FOUND, () -> approvals.getApprovalResult(999L));
        assertStatus(HttpStatus.NOT_FOUND, () -> approvals.getApprovedTarget(999L));
        ApprovalCaseResponse approved = approve();
        long approvalId = approved.getApproval().getApprovalId();
        var result = approvals.getApprovalResult(approvalId);
        assertThat(result.getApproverId()).isEqualTo(APPROVER.getUserId());
        assertThat(result.getVersionId()).isEqualTo(VERSION_ID);
        assertThat(approvals.getCurrentValidity(approvalId).getEffect()).isEqualTo(ApprovalEffect.VALID);
        assertThat(approvals.getRevocation(approvalId)).isNull();
        when(reviews.getConfirmedResult(VERSION_ID)).thenReturn(null);
        assertThatThrownBy(() -> approvals.getApprovalResult(approvalId)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 증명서는_구성원만_보고_없으면_404이며_지난_만료로는_공유하지_못한다() {
        ApprovalCaseResponse approved = approve();
        long certId = approved.getCertificateId(), approvalId = approved.getApproval().getApprovalId();
        assertStatus(HttpStatus.CONFLICT, () -> certificates.createShareLink(certId, null));
        issuer(signingKeys).issue(approvalId);
        assertThat(certificates.getCertificateData(certId).getSigningState()).isEqualTo(SigningState.READY);
        assertThat(certificates.getSignature(certId)).isNotBlank();
        assertThat(certificates.getCertificate(certId).getSerial()).matches("HAVE-[0-9]{4}-[0-9A-F]{6}");
        assertStatus(HttpStatus.BAD_REQUEST, () -> certificates.createShareLink(certId, Instant.now().minusSeconds(1)));
        assertStatus(HttpStatus.NOT_FOUND, () -> certificates.getCertificate(999L));
        assertStatus(HttpStatus.NOT_FOUND, () -> certificates.getCertificateByApproval(999L));
        assertStatus(HttpStatus.NOT_FOUND, () -> certificates.getCertificateData(999L));
        assertStatus(HttpStatus.CONFLICT, () -> certificates.disableShareLink(999L));
        when(authorization.isAuthorized(APPROVER.getUserId(), WORK_ID, AuthAction.VIEW)).thenReturn(false);
        assertStatus(HttpStatus.FORBIDDEN, () -> certificates.getCertificate(certId));
        assertStatus(HttpStatus.FORBIDDEN, () -> certificates.createShareLink(certId, null));
        assertStatus(HttpStatus.FORBIDDEN, () -> certificates.retryIssue(certId));
    }

    @Test
    void 공개_검증은_해시_형식을_보고_서명이_다른_키면_통과시키지_않는다() {
        ApprovalCaseResponse approved = approve();
        issuer(signingKeys).issue(approved.getApproval().getApprovalId());
        var share = certificates.createShareLink(approved.getCertificateId(), null);
        VerificationService verification = new VerificationService(certificates, approvals, signingKeys, audit);
        assertStatus(HttpStatus.BAD_REQUEST, () -> verification.verify(share.getToken(), "abc"));
        assertStatus(HttpStatus.NOT_FOUND, () -> verification.verify("짧은 토큰", null));
        VerificationService other = new VerificationService(certificates, approvals,
                new CertificateSigningKeys(keysDirectory.resolve("other").toString()), audit);
        assertThat(other.verify(share.getToken(), FILE_HASH).getSignature()).isEqualTo(SignatureVerdict.FAIL);
        assertThat(other.verify(share.getToken(), FILE_HASH).getEffect()).isEqualTo(ApprovalEffect.VALID);
    }

    @Test
    void 서비스_단독_호출에서_멱등_키가_비어_있으면_NPE_없이_400을_반환한다() {
        long caseId = approvals.getApprovalCase(VERSION_ID).getCaseId();
        assertStatus(HttpStatus.BAD_REQUEST, () -> approvals.approve(caseId, null, 5));
        assertStatus(HttpStatus.BAD_REQUEST, () -> approvals.reject(caseId, " ", 5, "사유"));

        ApprovalCaseResponse approved = approve();
        long approvalId = approved.getApproval().getApprovalId();
        assertStatus(HttpStatus.BAD_REQUEST, () -> approvals.revoke(approvalId, null, "철회 사유"));
    }

    private ApprovalCaseResponse approve() {
        return approvals.approve(approvals.getApprovalCase(VERSION_ID).getCaseId(), KEY, 5);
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
