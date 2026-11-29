package have.certificate;

import java.time.Instant;

import have.common.code.SigningState;

public final class Certificate {

    private final Long certificateId;
    private final long approvalId;
    private final String immutablePayload;
    private final SigningState signingState;
    private final String signature;
    private final String keyId;
    private final Instant issuedAt;

    public Certificate(Long certificateId, long approvalId, String immutablePayload,
            SigningState signingState, String signature, String keyId, Instant issuedAt) {
        this.certificateId = certificateId;
        this.approvalId = approvalId;
        this.immutablePayload = immutablePayload;
        this.signingState = signingState;
        this.signature = signature;
        this.keyId = keyId;
        this.issuedAt = issuedAt;
    }

    public Long getCertificateId() {
        return certificateId;
    }

    public long getApprovalId() {
        return approvalId;
    }

    public String getImmutablePayload() {
        return immutablePayload;
    }

    public SigningState getSigningState() {
        return signingState;
    }

    public String getSignature() {
        return signature;
    }

    public String getKeyId() {
        return keyId;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }
}
