package have.certificate;

import java.time.Instant;

public final class ShareLink {

    private final Long linkId;
    private final long certificateId;
    private final String tokenHash;
    private final Instant expiresAt;
    private final Instant disabledAt;

    public ShareLink(Long linkId, long certificateId, String tokenHash, Instant expiresAt, Instant disabledAt) {
        this.linkId = linkId;
        this.certificateId = certificateId;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.disabledAt = disabledAt;
    }

    public Long getLinkId() {
        return linkId;
    }

    public long getCertificateId() {
        return certificateId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getDisabledAt() {
        return disabledAt;
    }
}
