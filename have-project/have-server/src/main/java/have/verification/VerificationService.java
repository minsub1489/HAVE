package have.verification;

import java.time.Instant;

import have.approval.ApprovalService;
import have.approval.ApprovalValidity;
import have.approval.Revocation;
import have.audit.AuditPayload;
import have.audit.IAuditLog;
import have.certificate.Certificate;
import have.certificate.CertificatePayload;
import have.certificate.CertificateService;
import have.certificate.CertificateSigningKeys;
import have.common.ApiException;
import have.common.code.AuditAction;
import have.verification.VerificationResult.FileVerdict;
import have.verification.VerificationResult.SignatureVerdict;
import have.work.ReviewTarget;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 공개 검증 (06 Verification · IVerificationAPI, UC08). 서명 · 효력 · 파일을 따로 판정한다. 담당 C. */
@Service
public class VerificationService {

    private final CertificateService certificates;
    private final ApprovalService approvals;
    private final CertificateSigningKeys signingKeys;
    private final IAuditLog audit;

    public VerificationService(CertificateService certificates, ApprovalService approvals,
            CertificateSigningKeys signingKeys, IAuditLog audit) {
        this.certificates = certificates;
        this.approvals = approvals;
        this.signingKeys = signingKeys;
        this.audit = audit;
    }

    /**
     * UC08: 공유 토큰으로 승인 기록과 파일 검증 결과를 조회한다.
     * AuditLogService의 해시 체인 직렬화가 READ COMMITTED를 전제로 하므로 기본 격리 수준을 사용한다.
     *
     * @param token 공유 토큰
     * @param fileHash 클라이언트가 계산한 PDF SHA-256 해시 (선택)
     * @return 서명·승인 효력·파일 해시 독립 판정 결과
     */
    @Transactional
    public VerificationResult verify(String token, String fileHash) {
        Instant now = Instant.now();
        return getResult(certificates.getCertificateByToken(token, now), fileHash, now, true);
    }

    /**
     * UC08: 증명서 번호로 공개 검증 판정을 조회한다.
     * AuditLogService의 해시 체인 직렬화가 READ COMMITTED를 전제로 하므로 기본 격리 수준을 사용한다.
     *
     * @param serial 증명서 일련번호
     * @param fileHash 클라이언트가 계산한 PDF SHA-256 해시 (선택)
     * @return 서명·승인 효력·파일 해시 독립 판정 결과
     */
    @Transactional
    public VerificationResult verifyBySerial(String serial, String fileHash) {
        Instant now = Instant.now();
        return getResult(certificates.getCertificateBySerial(serial, now), fileHash, now, false);
    }

    private VerificationResult getResult(Certificate certificate, String fileHash, Instant now, boolean includeDetails) {
        if (fileHash != null && !fileHash.matches("[0-9a-fA-F]{64}")) {
            throw ApiException.badRequest("파일 해시는 SHA-256 형식(16진수 64자)으로 보내 주세요.");
        }

        long approvalId = certificate.getApprovalId();
        ReviewTarget target = approvals.getApprovedTarget(approvalId);
        ApprovalValidity validity = approvals.getCurrentValidity(approvalId);
        Revocation revocation = approvals.getRevocation(approvalId);
        boolean signed = signingKeys.verify(certificate.getKeyId(), certificate.getImmutablePayload(),
                certificate.getSignature());
        CertificatePayload payload = signed ? CertificatePayload.parse(certificate.getImmutablePayload()) : null;
        String approvedHash = payload == null ? target.getFileHash() : payload.getFileHash();
        FileVerdict file = getFileVerdict(fileHash, approvedHash);
        CertificatePayload details = includeDetails ? payload : null;

        audit.record(target.getWorkId(), null, AuditAction.VERIFY, AuditPayload.of(target.getVersionNo()));
        return new VerificationResult(details == null ? null : details.getTitle(), validity.getVersionNo(),
                details == null ? null : details.getFileName(), includeDetails ? approvedHash : null,
                CertificatePayload.getSerial(certificate),
                details == null ? null : details.getApprover().getName(), details == null ? null : details.getApprovedAt(),
                certificate.getIssuedAt(), signed ? SignatureVerdict.PASS : SignatureVerdict.FAIL,
                validity.getEffect(), validity.getLatestVersionNo(), validity.isLatest(),
                revocation == null ? null : revocation.getRevokedAt(),
                revocation == null || !includeDetails ? null : revocation.getReason(), file, now);
    }

    private static FileVerdict getFileVerdict(String sentHash, String approvedHash) {
        if (sentHash == null) {
            return FileVerdict.NOT_CHECKED;
        }
        return sentHash.equalsIgnoreCase(approvedHash) ? FileVerdict.MATCH : FileVerdict.DIFFERENT;
    }
}
