package have.approval;

import java.util.UUID;

import have.common.ApiException;

import org.springframework.dao.CannotSerializeTransactionException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ApprovalController {

    private final ApprovalService approvals;

    public ApprovalController(ApprovalService approvals) {
        this.approvals = approvals;
    }

    @GetMapping("/api/versions/{versionId}/approval-case")
    public ApprovalCaseResponse getApprovalCase(@PathVariable("versionId") long versionId) {
        try {
            return approvals.getApprovalCase(versionId);
        } catch (DuplicateKeyException | CannotSerializeTransactionException collision) {
            return approvals.getApprovalCase(versionId);
        }
    }

    @PostMapping("/api/approval-cases/{caseId}/approve")
    public ApprovalCaseResponse approve(@PathVariable("caseId") long caseId,
            @RequestHeader(name = "Idempotency-Key", required = false) String key,
            @RequestBody ApproveRequest body) {
        String normalizedKey = getDecisionKey(key);
        if (body.expectedRevision() == null || body.expectedRevision() < 0) {
            throw ApiException.badRequest("잠금 번호를 확인해 주세요.");
        }
        try {
            return approvals.approve(caseId, normalizedKey, body.expectedRevision());
        } catch (DuplicateKeyException | CannotSerializeTransactionException collision) {
            // 최초 호출의 트랜잭션이 롤백된 뒤 새로 읽어 재전송인지 확인한다.
            return approvals.approve(caseId, normalizedKey, body.expectedRevision());
        }
    }

    private static String getDecisionKey(String key) {
        try {
            UUID uuid = UUID.fromString(key == null ? "" : key);
            if (uuid.toString().equalsIgnoreCase(key)) {
                return uuid.toString();
            }
        } catch (IllegalArgumentException invalid) {
            // 형식 오류는 공통 API 오류로 돌려준다.
        }
        throw ApiException.badRequest("Idempotency-Key 헤더에 UUID를 넣어 주세요.");
    }

    public record ApproveRequest(Integer expectedRevision) {
    }
}
