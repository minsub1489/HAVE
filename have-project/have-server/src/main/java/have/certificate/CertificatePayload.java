package have.certificate;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import have.approval.ApprovalCaseResponse.UserRef;
import have.common.CanonicalJson;
import have.common.HashTool;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** 증명서의 변하지 않는 내용 (CERTIFICATE.immutable_payload). 정규화한 JSON으로 저장하고 서명한다. */
public class CertificatePayload {

    private final long certificateId;
    private final long workId;
    private final String title;
    private final long versionId;
    private final int n;
    private final String fileName;
    private final String fileHash;
    private final UserRef approver;
    private final Instant approvedAt;
    private final UserRef reviewer;
    private final String reviewDigest;

    @JsonCreator
    public CertificatePayload(@JsonProperty("certificateId") long certificateId, @JsonProperty("workId") long workId,
            @JsonProperty("title") String title, @JsonProperty("versionId") long versionId, @JsonProperty("n") int n,
            @JsonProperty("fileName") String fileName, @JsonProperty("fileHash") String fileHash,
            @JsonProperty("approver") UserRef approver, @JsonProperty("approvedAt") Instant approvedAt,
            @JsonProperty("reviewer") UserRef reviewer, @JsonProperty("reviewDigest") String reviewDigest) {
        this.certificateId = certificateId;
        this.workId = workId;
        this.title = title;
        this.versionId = versionId;
        this.n = n;
        this.fileName = fileName;
        this.fileHash = fileHash;
        this.approver = approver;
        this.approvedAt = approvedAt;
        this.reviewer = reviewer;
        this.reviewDigest = reviewDigest;
    }

    public long getCertificateId() {
        return certificateId;
    }

    public long getWorkId() {
        return workId;
    }

    public String getTitle() {
        return title;
    }

    public long getVersionId() {
        return versionId;
    }

    public int getN() {
        return n;
    }

    public String getFileName() {
        return fileName;
    }

    public String getFileHash() {
        return fileHash;
    }

    public UserRef getApprover() {
        return approver;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public UserRef getReviewer() {
        return reviewer;
    }

    public String getReviewDigest() {
        return reviewDigest;
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final DateTimeFormatter ISSUE_MONTH =
            DateTimeFormatter.ofPattern("yyMM", Locale.ROOT).withZone(ZoneOffset.UTC);

    public String getCanonical() {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("certificateId", certificateId);
        fields.put("workId", workId);
        fields.put("title", title);
        fields.put("versionId", versionId);
        fields.put("n", n);
        fields.put("fileName", fileName);
        fields.put("fileHash", fileHash);
        fields.put("approver", getUserFields(approver));
        fields.put("approvedAt", approvedAt.toString());
        fields.put("reviewer", getUserFields(reviewer));
        fields.put("reviewDigest", reviewDigest);
        return CanonicalJson.getCanonical(fields);
    }

    public static CertificatePayload parse(String payload) {
        try {
            return JSON.readValue(payload, CertificatePayload.class);
        } catch (JacksonException e) {
            throw new IllegalStateException("증명서 내용을 읽을 수 없습니다.", e);
        }
    }

    public static String getPayloadHash(Certificate certificate) {
        return certificate.getIssuedAt() == null ? null : HashTool.getTextSha256(certificate.getImmutablePayload());
    }

    public static String getSerial(Certificate certificate) {
        String hash = getPayloadHash(certificate);
        return hash == null ? null : "HAVE-" + ISSUE_MONTH.format(certificate.getIssuedAt()) + "-"
                + hash.substring(0, 6).toUpperCase(Locale.ROOT);
    }

    private static Map<String, Object> getUserFields(UserRef user) {
        return Map.of("userId", user.getUserId(), "name", user.getName());
    }
}
