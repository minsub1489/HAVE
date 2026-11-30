package have.certificate;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.fasterxml.jackson.annotation.JsonProperty;

import have.approval.ApprovalCaseResponse.RevocationView;
import have.approval.ApprovalCaseResponse.UserRef;
import have.approval.ApprovalService;
import have.approval.ApprovalValidity;
import have.approval.OutboxEvent;
import have.approval.Revocation;
import have.audit.AuditPayload;
import have.audit.IAuditLog;
import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.auth.User;
import have.common.ApiException;
import have.common.HashTool;
import have.common.code.ApprovalEffect;
import have.common.code.AuditAction;
import have.common.code.DeliveryState;
import have.common.code.SigningState;
import have.persistence.approval.ApprovalRepository;
import have.persistence.approval.CertificateRepository;
import have.work.ReviewTarget;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 증명서 조회 · 공유 링크 · 발급 재시도 (05 Certificate · ICertificateAPI · ICertificateData, UC07). 담당 C. */
@Service
public class CertificateService implements ICertificateData {

    private static final Pattern SERIAL = Pattern.compile("HAVE-[0-9]{2}(0[1-9]|1[0-2])-[0-9A-F]{6}");

    private final CertificateRepository certificates;
    private final ApprovalRepository approvals;
    private final ApprovalService approvalService;
    private final IAuthorization authorization;
    private final IAuditLog audit;
    private final SecureRandom random = new SecureRandom();

    public CertificateService(CertificateRepository certificates, ApprovalRepository approvals,
            ApprovalService approvalService, IAuthorization authorization, IAuditLog audit) {
        this.certificates = certificates;
        this.approvals = approvals;
        this.approvalService = approvalService;
        this.authorization = authorization;
        this.audit = audit;
    }

    @Override
    public CertificateData getCertificateData(long certId) {
        Certificate certificate = requireCertificate(certificates.getById(certId));
        return new CertificateData(certificate.getCertificateId(), certificate.getApprovalId(),
                certificate.getImmutablePayload(), certificate.getSigningState(), certificate.getKeyId(),
                certificate.getIssuedAt());
    }

    @Override
    public String getSignature(long certId) {
        return requireCertificate(certificates.getById(certId)).getSignature();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CertificateView getCertificate(long certId) {
        User user = authorization.getCurrentUser();
        return getView(requireCertificate(certificates.getById(certId)), user);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CertificateView getCertificateByApproval(long approvalId) {
        User user = authorization.getCurrentUser();
        return getView(requireCertificate(certificates.getByApproval(approvalId)), user);
    }

    @Transactional
    public CreatedShareLink createShareLink(long certId, Instant expiresAt) {
        User user = authorization.getCurrentUser();
        Certificate certificate = requireCertificate(certificates.getById(certId));
        ReviewTarget target = approvalService.getApprovedTarget(certificate.getApprovalId());
        requireMember(target.getWorkId(), user);
        if (certificate.getSigningState() != SigningState.READY) {
            throw ApiException.conflict("발급이 끝난 증명서만 공유할 수 있어요.");
        }
        Instant now = Instant.now();
        Instant expiration = expiresAt == null ? null : expiresAt.truncatedTo(ChronoUnit.MICROS);
        if (expiration != null && !expiration.isAfter(now)) {
            throw ApiException.badRequest("공유 링크 만료 시각은 현재보다 뒤여야 해요.");
        }
        byte[] entropy = new byte[16];
        random.nextBytes(entropy);
        String token = HexFormat.of().formatHex(entropy);
        ShareLink link = certificates.saveLink(new ShareLink(null, certId, HashTool.getTextSha256(token),
                expiration, null));
        audit.record(target.getWorkId(), user.getUserId(), AuditAction.SHARE_LINK_CREATED,
                AuditPayload.of(target.getVersionNo()));
        return new CreatedShareLink(link.getLinkId(), token, expiration);
    }

    /** UC07 — 실패한 증명서의 기존 발급 요청을 다시 대기열에 넣는다. */
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public CertificateView retryIssue(long certId) {
        User user = authorization.getCurrentUser();
        Certificate certificate = requireCertificate(certificates.getById(certId));
        ReviewTarget target = approvalService.getApprovedTarget(certificate.getApprovalId());
        requireMember(target.getWorkId(), user);
        OutboxEvent event = approvals.getIssue(certId);
        if (certificate.getSigningState() != SigningState.FAILED
                || event == null || event.getDeliveryState() != DeliveryState.FAILED) {
            throw ApiException.conflict("발급에 실패한 증명서만 다시 시도할 수 있어요.");
        }
        Certificate pending = certificates.save(new Certificate(certId, certificate.getApprovalId(),
                certificate.getImmutablePayload(), SigningState.PENDING, null, null, null));
        approvals.saveIssue(new OutboxEvent(event.getEventId(), certId, DeliveryState.PENDING, event.getRetryCount()));
        audit.record(target.getWorkId(), user.getUserId(), AuditAction.RETRY_ISSUE, AuditPayload.of(target.getVersionNo()));
        return getView(pending, user);
    }

    /** UC07 — 한 링크만 중지한다. */
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public ShareLinkView disableShareLink(long linkId) {
        User user = authorization.getCurrentUser();
        ShareLink link = certificates.getLink(linkId);
        if (link == null) {
            throw ApiException.conflict("이미 중지했거나 없는 링크예요.");
        }
        Certificate certificate = requireCertificate(certificates.getById(link.getCertificateId()));
        ReviewTarget target = approvalService.getApprovedTarget(certificate.getApprovalId());
        requireMember(target.getWorkId(), user);
        if (link.getDisabledAt() != null) {
            throw ApiException.conflict("이미 중지했거나 없는 링크예요.");
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        certificates.saveLink(new ShareLink(linkId, link.getCertificateId(), link.getTokenHash(), link.getExpiresAt(), now));
        audit.record(target.getWorkId(), user.getUserId(), AuditAction.SHARE_LINK_DISABLED,
                AuditPayload.of(target.getVersionNo()));
        return new ShareLinkView(linkId, "DISABLED", link.getExpiresAt(), now);
    }

    /** 06의 공개 토큰 조회. 로그인 세션과 독립적이며 공유 불가 사유를 구분하지 않는다. */
    public Certificate getCertificateByToken(String token, Instant now) {
        if (token == null || !token.matches("[0-9a-f]{32}")) {
            throw unidentified();
        }
        ShareLink link = certificates.getLinkByTokenHash(HashTool.getTextSha256(token));
        if (link == null || !getState(link, now).equals("ACTIVE")) {
            throw unidentified();
        }
        Certificate certificate = certificates.getById(link.getCertificateId());
        if (certificate == null || certificate.getSigningState() != SigningState.READY) {
            throw unidentified();
        }
        return certificate;
    }

    /** UC08: 유효한 공유 링크가 하나 이상 있는 증명서를 번호로 조회한다. */
    public Certificate getCertificateBySerial(String serial, Instant now) {
        String normalized = serial == null ? "" : serial.strip().toUpperCase(Locale.ROOT);
        if (!SERIAL.matcher(normalized).matches()) {
            throw unidentified();
        }
        Certificate certificate = certificates.getBySerial(normalized);
        if (certificate == null || certificates.getLinks(certificate.getCertificateId()).stream()
                .noneMatch(link -> getState(link, now).equals("ACTIVE"))) {
            throw unidentified();
        }
        return certificate;
    }

    private CertificateView getView(Certificate certificate, User user) {
        long approvalId = certificate.getApprovalId();
        ReviewTarget target = approvalService.getApprovedTarget(approvalId);
        requireMember(target.getWorkId(), user);
        CertificatePayload payload = CertificatePayload.parse(certificate.getImmutablePayload());
        ApprovalValidity validity = approvalService.getCurrentValidity(approvalId);
        Revocation revocation = approvalService.getRevocation(approvalId);
        RevocationView revocationView = revocation == null ? null : new RevocationView(revocation.getRevocationId(),
                payload.getApprover(), revocation.getReason(), revocation.getRevokedAt());
        OutboxEvent issue = approvals.getIssue(certificate.getCertificateId());
        int retryCount = issue == null ? 0 : issue.getRetryCount();
        Instant now = Instant.now();
        List<ShareLinkView> links = certificates.getLinks(certificate.getCertificateId()).stream()
                .map(link -> new ShareLinkView(link.getLinkId(), getState(link, now), link.getExpiresAt(),
                        link.getDisabledAt()))
                .toList();
        return new CertificateView(certificate.getCertificateId(), approvalId, target.getWorkId(),
                target.getVersionId(), validity.getVersionNo(), payload.getTitle(), payload.getFileName(), payload.getFileHash(),
                certificate.getSigningState(), CertificatePayload.getSerial(certificate), certificate.getKeyId(),
                certificate.getIssuedAt(), CertificatePayload.getPayloadHash(certificate), payload.getApprover(),
                payload.getApprovedAt(), payload.getReviewer(), validity.getEffect(), validity.getLatestVersionNo(),
                validity.isLatest(), revocationView, retryCount, links);
    }

    private void requireMember(long workId, User user) {
        if (!authorization.isAuthorized(user.getUserId(), workId, AuthAction.VIEW)) {
            throw ApiException.forbidden("이 작업의 구성원만 증명서를 볼 수 있어요.");
        }
    }

    private static String getState(ShareLink link, Instant now) {
        if (link.getDisabledAt() != null) {
            return "DISABLED";
        }
        return link.getExpiresAt() != null && !link.getExpiresAt().isAfter(now) ? "EXPIRED" : "ACTIVE";
    }

    private static Certificate requireCertificate(Certificate certificate) {
        if (certificate == null) {
            throw ApiException.notFound("증명서를 찾을 수 없어요.");
        }
        return certificate;
    }

    private static ApiException unidentified() {
        return ApiException.notFound("승인 기록을 찾을 수 없어요");
    }

    /** 증명서 응답 (docs/api.md 2.6). */
    public static class CertificateView {

        private final long certificateId;
        private final long approvalId;
        private final long workId;
        private final long versionId;
        private final int versionNo;
        private final String title;
        private final String fileName;
        private final String fileHash;
        private final SigningState signingState;
        private final String serial;
        private final String keyId;
        private final Instant issuedAt;
        private final String payloadHash;
        private final UserRef approver;
        private final Instant approvedAt;
        private final UserRef reviewer;
        private final ApprovalEffect effect;
        private final int latestVersionNo;
        private final boolean isLatest;
        private final RevocationView revocation;
        private final int retryCount;
        private final List<ShareLinkView> shareLinks;

        public CertificateView(long certificateId, long approvalId, long workId, long versionId, int versionNo, String title,
                String fileName, String fileHash, SigningState signingState, String serial, String keyId, Instant issuedAt,
                String payloadHash, UserRef approver, Instant approvedAt, UserRef reviewer, ApprovalEffect effect, int latestVersionNo,
                boolean isLatest, RevocationView revocation, int retryCount, List<ShareLinkView> shareLinks) {
            this.certificateId = certificateId;
            this.approvalId = approvalId;
            this.workId = workId;
            this.versionId = versionId;
            this.versionNo = versionNo;
            this.title = title;
            this.fileName = fileName;
            this.fileHash = fileHash;
            this.signingState = signingState;
            this.serial = serial;
            this.keyId = keyId;
            this.issuedAt = issuedAt;
            this.payloadHash = payloadHash;
            this.approver = approver;
            this.approvedAt = approvedAt;
            this.reviewer = reviewer;
            this.effect = effect;
            this.latestVersionNo = latestVersionNo;
            this.isLatest = isLatest;
            this.revocation = revocation;
            this.retryCount = retryCount;
            this.shareLinks = shareLinks;
        }

        public long getCertificateId() {
            return certificateId;
        }

        public long getApprovalId() {
            return approvalId;
        }

        public long getWorkId() {
            return workId;
        }

        public long getVersionId() {
            return versionId;
        }

        public int getVersionNo() {
            return versionNo;
        }

        public String getTitle() {
            return title;
        }

        public String getFileName() {
            return fileName;
        }

        public String getFileHash() {
            return fileHash;
        }

        public SigningState getSigningState() {
            return signingState;
        }

        public String getSerial() {
            return serial;
        }

        public String getKeyId() {
            return keyId;
        }

        public Instant getIssuedAt() {
            return issuedAt;
        }

        public String getPayloadHash() {
            return payloadHash;
        }

        public UserRef getApprover() {
            return approver;
        }

        public Instant getApprovedAt() {
            return approvedAt;
        }

        public UserRef getReviewer() {
            return reviewer;
        }

        public ApprovalEffect getEffect() {
            return effect;
        }

        public int getLatestVersionNo() {
            return latestVersionNo;
        }

        @JsonProperty("isLatest")
        public boolean isLatest() {
            return isLatest;
        }

        public RevocationView getRevocation() {
            return revocation;
        }

        public int getRetryCount() {
            return retryCount;
        }

        public List<ShareLinkView> getShareLinks() {
            return shareLinks;
        }
    }

    /** 공유 링크 한 건. 토큰 원문은 싣지 않는다. */
    public static class ShareLinkView {

        private final long linkId;
        private final String state;
        private final Instant expiresAt;
        private final Instant disabledAt;

        public ShareLinkView(long linkId, String state, Instant expiresAt, Instant disabledAt) {
            this.linkId = linkId;
            this.state = state;
            this.expiresAt = expiresAt;
            this.disabledAt = disabledAt;
        }

        public long getLinkId() {
            return linkId;
        }

        public String getState() {
            return state;
        }

        public Instant getExpiresAt() {
            return expiresAt;
        }

        public Instant getDisabledAt() {
            return disabledAt;
        }
    }

    /** 방금 만든 공유 링크. 토큰 원문은 여기에만 있다. */
    public static class CreatedShareLink {

        private final long linkId;
        private final String token;
        private final Instant expiresAt;

        public CreatedShareLink(long linkId, String token, Instant expiresAt) {
            this.linkId = linkId;
            this.token = token;
            this.expiresAt = expiresAt;
        }

        public long getLinkId() {
            return linkId;
        }

        public String getToken() {
            return token;
        }

        public Instant getExpiresAt() {
            return expiresAt;
        }
    }
}
