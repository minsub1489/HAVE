package have.work.model;

import java.time.Instant;

import have.common.code.WorkStatus;

/**
 * 결과물 버전 (WORK_VERSION). 상태는 WorkStatusSubject.setWorkStatus만 바꾼다. 클래스 v3 ③.
 * 저장 대응은 have.persistence.work.WorkVersionMapping이다(가이드라인 5.5).
 */
public class WorkVersion {

    private final Long versionId;
    private final long workId;
    private final int versionNo;
    private final String fileHash;
    private final String fileUri;
    private WorkStatus status;
    private final String changeReason;
    private final Instant createdAt;
    private int revision;

    public WorkVersion(Long versionId, long workId, int versionNo, String fileHash, String fileUri, WorkStatus status, String changeReason, Instant createdAt, int revision) {
        this.versionId = versionId;
        this.workId = workId;
        this.versionNo = versionNo;
        this.fileHash = fileHash;
        this.fileUri = fileUri;
        this.status = status;
        this.changeReason = changeReason;
        this.createdAt = createdAt;
        this.revision = revision;
    }

    /** 자동 번호. 저장 전에는 null */
    public Long getVersionId() {
        return versionId;
    }

    public long getWorkId() {
        return workId;
    }

    /** 1부터 */
    public int getVersionNo() {
        return versionNo;
    }

    /** 등록 당시 파일의 SHA-256(소문자 16진수 64자) */
    public String getFileHash() {
        return fileHash;
    }

    /** 파일 저장 키. 마지막 구간이 원래 파일 이름이다(열린 항목 3). 응답에 싣지 않는다 */
    public String getFileUri() {
        return fileUri;
    }

    public WorkStatus getStatus() {
        return status;
    }

    public void setStatus(WorkStatus status) {
        this.status = status;
    }

    /** v2부터의 변경 사유. v1은 null */
    public String getChangeReason() {
        return changeReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /** 낙관적 잠금 번호. 상태가 바뀔 때마다 1씩 는다 */
    public int getRevision() {
        return revision;
    }

    public void setRevision(int revision) {
        this.revision = revision;
    }
}
