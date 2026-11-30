package have.work.service;

import java.time.Instant;

import have.common.code.WorkStatus;

import com.fasterxml.jackson.annotation.JsonInclude;

/** 작업 목록의 버전 요약 (docs/api.md 4.2의 latestVersion · versions). versions의 항목은 createdAt을 싣지 않는다. */
public class VersionSummary {

    private final long versionId;
    private final int versionNo;
    private final WorkStatus status;
    private final Instant createdAt;

    public VersionSummary(long versionId, int versionNo, WorkStatus status, Instant createdAt) {
        this.versionId = versionId;
        this.versionNo = versionNo;
        this.status = status;
        this.createdAt = createdAt;
    }

    public long getVersionId() {
        return versionId;
    }

    public int getVersionNo() {
        return versionNo;
    }

    public WorkStatus getStatus() {
        return status;
    }

    /** latestVersion에만. versions의 항목은 null이라 빠진다 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public Instant getCreatedAt() {
        return createdAt;
    }
}
