package have.certificate;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import have.approval.ApprovalService;
import have.approval.OutboxEvent;
import have.audit.AuditPayload;
import have.audit.IAuditLog;
import have.audit.INotification;
import have.common.code.AuditAction;
import have.common.code.DeliveryState;
import have.common.code.NotificationType;
import have.common.code.SigningState;
import have.persistence.approval.ApprovalRepository;
import have.persistence.approval.CertificateRepository;
import have.work.ReviewTarget;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 발급 요청 한 건을 처리한다: 서명하고 발급 결과와 이력 · 알림을 남긴다 (UC07). 담당 C. */
@Service
public class CertificateIssuer {

    private static final Logger LOG = LoggerFactory.getLogger(CertificateIssuer.class);
    private final ApprovalService approvalService;
    private final ApprovalRepository approvals;
    private final CertificateRepository certificates;
    private final CertificateSigningKeys signingKeys;
    private final IAuditLog audit;
    private final INotification notifications;

    public CertificateIssuer(ApprovalService approvalService, ApprovalRepository approvals,
            CertificateRepository certificates, CertificateSigningKeys signingKeys, IAuditLog audit,
            INotification notifications) {
        this.approvalService = approvalService;
        this.approvals = approvals;
        this.certificates = certificates;
        this.signingKeys = signingKeys;
        this.audit = audit;
        this.notifications = notifications;
    }

    @Transactional(isolation = Isolation.SERIALIZABLE)
    public void issue(long approvalId) {
        Certificate certificate = certificates.getByApproval(approvalId);
        if (certificate == null || certificate.getSigningState() != SigningState.PENDING) {
            return;
        }
        OutboxEvent event = approvals.getIssue(certificate.getCertificateId());
        if (event == null || event.getDeliveryState() != DeliveryState.PENDING) {
            return;
        }
        ReviewTarget target = approvalService.getApprovedTarget(approvalId);
        AuditPayload payload = AuditPayload.of(target.getVersionNo());
        CertificateSigningKeys.SignedPayload signed;
        try {
            signed = signingKeys.sign(certificate.getImmutablePayload());
        } catch (IOException | GeneralSecurityException e) {
            LOG.warn("증명서 {} 서명 실패", certificate.getCertificateId(), e);
            certificates.save(new Certificate(certificate.getCertificateId(), approvalId,
                    certificate.getImmutablePayload(), SigningState.FAILED, null, null, null));
            approvals.saveIssue(new OutboxEvent(event.getEventId(), event.getCertificateId(),
                    DeliveryState.FAILED, event.getRetryCount() + 1));
            audit.record(target.getWorkId(), null, AuditAction.ISSUE_FAILED, payload);
            return;
        }

        certificates.save(new Certificate(certificate.getCertificateId(), approvalId, certificate.getImmutablePayload(),
                SigningState.READY, signed.getSignature(), signed.getKeyId(), Instant.now().truncatedTo(ChronoUnit.MICROS)));
        approvals.saveIssue(new OutboxEvent(event.getEventId(), event.getCertificateId(),
                DeliveryState.DELIVERED, event.getRetryCount()));
        audit.record(target.getWorkId(), null, AuditAction.ISSUE_CERTIFICATE, payload);
        notifications.notify(target.getAuthorId(), NotificationType.CERTIFICATE_ISSUED, target.getVersionId());
    }
}
