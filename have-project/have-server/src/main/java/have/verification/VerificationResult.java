package have.verification;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;

import have.common.code.ApprovalEffect;

public record VerificationResult(String title, int versionNo, String fileName, String fileHash, String serial,
        String approver, Instant approvedAt, Instant issuedAt, SignatureVerdict signature, ApprovalEffect effect,
        int latestVersionNo, @JsonProperty("isLatest") boolean isLatest, Instant revokedAt, String revocationReason,
        FileVerdict file, Instant verifiedAt) {

    public enum SignatureVerdict {
        PASS, FAIL
    }

    public enum FileVerdict {
        MATCH, DIFFERENT, NOT_CHECKED
    }
}
