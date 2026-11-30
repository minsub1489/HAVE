package have.approval;

import java.util.UUID;
import java.util.function.Supplier;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import have.approval.ApprovalCaseResponse.ApprovalView;

import have.common.ApiException;

import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** 승인 건 조회 · 승인 · 반려 · 철회 진입점 (docs/api.md 6절). 담당 C. */
@RestController
public class ApprovalController {

    private final ApprovalService approvals;

    public ApprovalController(ApprovalService approvals) {
        this.approvals = approvals;
    }

    @GetMapping("/api/versions/{versionId}/approval-case")
    public ApprovalCaseResponse getApprovalCase(@PathVariable("versionId") long versionId) {
        return retryCollision(() -> approvals.getApprovalCase(versionId));
    }

    @PostMapping("/api/approval-cases/{caseId}/approve")
    public ApprovalCaseResponse approve(@PathVariable("caseId") long caseId,
            @RequestHeader(name = "Idempotency-Key", required = false) String key,
            @RequestBody DecisionRequest body) {
        String normalizedKey = getDecisionKey(key);
        int revision = requireRevision(body.getExpectedRevision());
        return retryCollision(() -> approvals.approve(caseId, normalizedKey, revision));
    }

    @PostMapping("/api/approval-cases/{caseId}/reject")
    public ApprovalCaseResponse reject(@PathVariable("caseId") long caseId,
            @RequestHeader(name = "Idempotency-Key", required = false) String key,
            @RequestBody DecisionRequest body) {
        String normalizedKey = getDecisionKey(key);
        int revision = requireRevision(body.getExpectedRevision());
        return retryCollision(() -> approvals.reject(caseId, normalizedKey, revision, body.getReason()));
    }

    @PostMapping("/api/approvals/{approvalId}/revoke")
    public ApprovalView revoke(@PathVariable("approvalId") long approvalId,
            @RequestHeader(name = "Idempotency-Key", required = false) String key,
            @RequestBody DecisionRequest body) {
        String normalizedKey = getDecisionKey(key);
        return retryCollision(() -> approvals.revoke(approvalId, normalizedKey, body.getReason()));
    }

    private static <T> T retryCollision(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (DuplicateKeyException | ConcurrencyFailureException collision) {
            // 앞 호출이 롤백된 뒤 새 트랜잭션에서 결정 키를 확인한다.
            return operation.get();
        }
    }

    private static int requireRevision(Integer revision) {
        if (revision == null || revision < 0) {
            throw ApiException.badRequest("잠금 번호를 확인해 주세요.");
        }
        return revision;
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

    public static final class DecisionRequest {
        private final Integer expectedRevision;
        private final String reason;

        @JsonCreator
        public DecisionRequest(@JsonProperty("expectedRevision") Integer expectedRevision,
                @JsonProperty("reason") String reason) {
            this.expectedRevision = expectedRevision;
            this.reason = reason;
        }

        public Integer getExpectedRevision() {
            return expectedRevision;
        }

        public String getReason() {
            return reason;
        }
    }
}
