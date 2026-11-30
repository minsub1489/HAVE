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
                payload.approver(), revocation.getReason(), revocation.getRevokedAt());
        OutboxEvent issue = approvals.getIssue(certificate.getCertificateId());
        int retryCount = issue == null ? 0 : issue.getRetryCount();
        Instant now = Instant.now();
        List<ShareLinkView> links = certificates.getLinks(certificate.getCertificateId()).stream()
                .map(link -> new ShareLinkView(link.getLinkId(), getState(link, now), link.getExpiresAt(),
                        link.getDisabledAt()))
                .toList();
        return new CertificateView(certificate.getCertificateId(), approvalId, target.getWorkId(),
                target.getVersionId(), validity.getVersionNo(), payload.title(), payload.fileName(), payload.fileHash(),
                certificate.getSigningState(), CertificatePayload.getSerial(certificate), certificate.getKeyId(),
                certificate.getIssuedAt(), CertificatePayload.getPayloadHash(certificate), payload.approver(),
                payload.approvedAt(), payload.reviewer(), validity.getEffect(), validity.getLatestVersionNo(),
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

    public record CertificateView(long certificateId, long approvalId, long workId, long versionId, int versionNo,
            String title, String fileName, String fileHash, SigningState signingState, String serial, String keyId,
            Instant issuedAt, String payloadHash, UserRef approver, Instant approvedAt, UserRef reviewer,
            ApprovalEffect effect, int latestVersionNo, @JsonProperty("isLatest") boolean isLatest,
            RevocationView revocation, int retryCount, List<ShareLinkView> shareLinks) {
    }

    public record ShareLinkView(long linkId, String state, Instant expiresAt, Instant disabledAt) {
    }

    public record CreatedShareLink(long linkId, String token, Instant expiresAt) {
    }
}
