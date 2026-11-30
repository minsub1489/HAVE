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
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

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

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public VerificationResult verify(String token, String fileHash) {
        Instant now = Instant.now();
        Certificate certificate = certificates.getCertificateByToken(token, now);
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
        String approvedHash = payload == null ? target.getFileHash() : payload.fileHash();
        FileVerdict file = getFileVerdict(fileHash, approvedHash);

        audit.record(target.getWorkId(), null, AuditAction.VERIFY, AuditPayload.of(target.getVersionNo()));
        return new VerificationResult(payload == null ? null : payload.title(), validity.getVersionNo(),
                payload == null ? null : payload.fileName(), approvedHash, CertificatePayload.getSerial(certificate),
                payload == null ? null : payload.approver().name(), payload == null ? null : payload.approvedAt(),
                certificate.getIssuedAt(), signed ? SignatureVerdict.PASS : SignatureVerdict.FAIL,
                validity.getEffect(), validity.getLatestVersionNo(), validity.isLatest(),
                revocation == null ? null : revocation.getRevokedAt(),
                revocation == null ? null : revocation.getReason(), file, now);
    }

    private static FileVerdict getFileVerdict(String sentHash, String approvedHash) {
        if (sentHash == null) {
            return FileVerdict.NOT_CHECKED;
        }
        return sentHash.equalsIgnoreCase(approvedHash) ? FileVerdict.MATCH : FileVerdict.DIFFERENT;
    }
}
