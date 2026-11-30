package have.certificate;

import have.approval.Approval;
import have.approval.ApprovalCase;
import have.approval.OutboxEvent;
import have.common.code.DeliveryState;
import have.common.code.WorkStatus;
import have.persistence.approval.ApprovalRepository;
import have.persistence.approval.CertificateRepository;
import have.work.status.StatusChange;
import have.work.status.WorkStatusObserver;
import have.work.status.WorkStatusSubject;

import org.springframework.stereotype.Component;

/** 옵서버 패턴의 ConcreteObserver. 승인되면 같은 트랜잭션에서 증명서 발급 요청을 남긴다. 담당 C. */
@Component
public class CertificateIssueObserver implements WorkStatusObserver {

    private final ApprovalRepository approvals;
    private final CertificateRepository certificates;

    public CertificateIssueObserver(ApprovalRepository approvals, CertificateRepository certificates) {
        this.approvals = approvals;
        this.certificates = certificates;
    }

    @Override
    public void update(WorkStatusSubject subject) {
        StatusChange change = subject.getState();
        if (change.getTo() != WorkStatus.APPROVED) {
            return;
        }
        ApprovalCase approvalCase = approvals.getByVersion(change.getVersionId());
        if (approvalCase == null) {
            throw new IllegalStateException("승인 상태 변경에 해당하는 승인 건이 없습니다.");
        }
        Approval approval = approvals.getApprovalByCase(approvalCase.getCaseId());
        Certificate certificate = approval == null ? null : certificates.getByApproval(approval.getApprovalId());
        if (certificate == null) {
            throw new IllegalStateException("승인 상태 변경에 해당하는 증명서가 없습니다.");
        }
        long certificateId = certificate.getCertificateId();
        if (approvals.getIssue(certificateId) == null) {
            approvals.saveIssue(new OutboxEvent(null, certificateId, DeliveryState.PENDING, 0));
        }
    }
}
