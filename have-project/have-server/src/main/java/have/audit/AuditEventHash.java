package have.audit;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import have.common.CanonicalJson;
import have.common.HashTool;
import have.common.code.AuditAction;

/** 감사 이력 기록과 C17에서 같은 해시를 계산하기 위한 규칙이다. */
public final class AuditEventHash {

    private AuditEventHash() {
    }

    /** 이전 해시 뒤에 키 정렬 JSON을 붙여 UTF-8 SHA-256을 계산한다. 선택 값도 null로 포함한다. */
    public static String getHash(String prevHash, long workId, Integer versionNo, Long actorId,
            AuditAction action, String reason, Instant occurredAt) {
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("workId", workId);
        content.put("versionNo", versionNo);
        content.put("actorId", actorId);
        content.put("action", action.name());
        content.put("reason", reason);
        content.put("occurredAt", occurredAt.toString());
        return HashTool.getTextSha256(prevHash + CanonicalJson.getCanonical(content));
    }
}
