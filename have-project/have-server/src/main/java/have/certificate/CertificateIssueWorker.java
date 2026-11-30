package have.certificate;

import have.approval.IApprovalStatus;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** 서명 작업자. 커밋된 발급 요청을 주기적으로 처리한다 (UC07). 담당 C. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class CertificateIssueWorker {

    private static final Logger LOG = LoggerFactory.getLogger(CertificateIssueWorker.class);
    private final IApprovalStatus approvalStatus;
    private final CertificateIssuer issuer;

    public CertificateIssueWorker(IApprovalStatus approvalStatus, CertificateIssuer issuer) {
        this.approvalStatus = approvalStatus;
        this.issuer = issuer;
    }

    @Scheduled(fixedDelay = 2000, initialDelay = 2000)
    public void processPendingIssues() {
        for (long approvalId : approvalStatus.getPendingIssues()) {
            try {
                issuer.issue(approvalId);
            } catch (RuntimeException e) {
                // 각 요청은 별도 트랜잭션으로 처리한다. DB 오류가 난 요청은 다음 실행에서 다시 읽는다.
                LOG.warn("승인 {}의 증명서 발급 요청 처리 실패", approvalId, e);
            }
        }
    }
}
