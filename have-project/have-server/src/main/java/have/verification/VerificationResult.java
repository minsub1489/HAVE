package have.verification;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;

import have.common.code.ApprovalEffect;

/** 공개 검증 응답 (docs/api.md 8.1). 세 판정(서명 · 효력 · 파일)을 따로 준다. */
public class VerificationResult {

    private final String title;
    private final int versionNo;
    private final String fileName;
    private final String fileHash;
    private final String serial;
    private final String approver;
    private final Instant approvedAt;
    private final Instant issuedAt;
    private final SignatureVerdict signature;
    private final ApprovalEffect effect;
    private final int latestVersionNo;
    private final boolean isLatest;
    private final Instant revokedAt;
    private final String revocationReason;
    private final FileVerdict file;
    private final Instant verifiedAt;

    public VerificationResult(String title, int versionNo, String fileName, String fileHash, String serial, String approver,
            Instant approvedAt, Instant issuedAt, SignatureVerdict signature, ApprovalEffect effect, int latestVersionNo, boolean isLatest,
            Instant revokedAt, String revocationReason, FileVerdict file, Instant verifiedAt) {
        this.title = title;
        this.versionNo = versionNo;
        this.fileName = fileName;
        this.fileHash = fileHash;
        this.serial = serial;
        this.approver = approver;
        this.approvedAt = approvedAt;
        this.issuedAt = issuedAt;
        this.signature = signature;
        this.effect = effect;
        this.latestVersionNo = latestVersionNo;
        this.isLatest = isLatest;
        this.revokedAt = revokedAt;
        this.revocationReason = revocationReason;
        this.file = file;
        this.verifiedAt = verifiedAt;
    }

    public String getTitle() {
        return title;
    }

    public int getVersionNo() {
        return versionNo;
    }

    public String getFileName() {
        return fileName;
    }

    public String getFileHash() {
        return fileHash;
    }

    public String getSerial() {
        return serial;
    }

    public String getApprover() {
        return approver;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public SignatureVerdict getSignature() {
        return signature;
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

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public String getRevocationReason() {
        return revocationReason;
    }

    public FileVerdict getFile() {
        return file;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public enum SignatureVerdict {
        PASS, FAIL
    }

    public enum FileVerdict {
        MATCH, DIFFERENT, NOT_CHECKED
    }
}
