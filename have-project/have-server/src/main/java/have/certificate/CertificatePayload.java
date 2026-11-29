package have.certificate;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import have.approval.ApprovalCaseResponse.UserRef;
import have.common.CanonicalJson;
import have.common.HashTool;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

public record CertificatePayload(long certificateId, long workId, String title, long versionId, int n,
        String fileName, String fileHash, UserRef approver, Instant approvedAt, UserRef reviewer, String reviewDigest) {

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
        return Map.of("userId", user.userId(), "name", user.name());
    }
}
